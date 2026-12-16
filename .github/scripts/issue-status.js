// Keeps issue status labels and the project board (GitHub Projects v2) in step.
// Called by .github/workflows/issue-status.yml through actions/github-script.

const STATUS_LABELS = ['status: open', 'status: in progress', 'status: in review'];
const CLOSING_REF = /\b(?:close[sd]?|fix(?:e[sd])?|resolve[sd]?):?\s+#(\d+)\b/gi;

module.exports = async ({ github, context, core }) => {
  const { owner, repo } = context.repo;
  const board = await openBoard({ core });

  // Sets one status label and removes the others. Returns the issue with its new labels.
  async function setStatusLabel(issue, label) {
    const names = issue.labels.map((l) => (typeof l === 'string' ? l : l.name));
    for (const old of names.filter((n) => STATUS_LABELS.includes(n) && n !== label)) {
      await github.rest.issues.removeLabel({ owner, repo, issue_number: issue.number, name: old });
    }
    if (!names.includes(label)) {
      await github.rest.issues.addLabels({ owner, repo, issue_number: issue.number, labels: [label] });
    }
    core.info(`#${issue.number}: ${label}`);
    const { data } = await github.rest.issues.get({ owner, repo, issue_number: issue.number });
    return data;
  }

  async function openIssue(number) {
    try {
      const { data } = await github.rest.issues.get({ owner, repo, issue_number: number });
      if (data.pull_request) return null;
      return data;
    } catch (e) {
      if (e.status === 404) return null;
      throw e;
    }
  }

  function closingRefs(body) {
    return [...new Set([...(body || '').matchAll(CLOSING_REF)].map((m) => Number(m[1])))];
  }

  // Label changes made with GITHUB_TOKEN trigger no further runs, so every run updates the
  // board for the issues it touched itself.
  if (context.eventName === 'issues') {
    await board.sync(context.payload.issue);
    return;
  }

  if (context.eventName === 'pull_request') {
    const pr = context.payload.pull_request;
    if (pr.head.repo?.full_name !== `${owner}/${repo}`) {
      core.notice('Pull request from a fork: its token cannot change issues. Set the labels by hand.');
      return;
    }
    for (const number of closingRefs(pr.body)) {
      let issue = await openIssue(number);
      if (!issue || issue.state !== 'open') continue;
      if (pr.state === 'open' && !pr.draft) {
        issue = await setStatusLabel(issue, 'status: in review');
      } else if (!pr.merged) {
        // Closed without merge, or back to draft. A merge closes the issue itself.
        issue = await setStatusLabel(issue, 'status: in progress');
      }
      await board.sync(issue);
    }
    return;
  }

  // workflow_dispatch: bring every issue up to date.
  const inReview = new Set();
  const pulls = await github.paginate(github.rest.pulls.list, { owner, repo, state: 'open', per_page: 100 });
  for (const pr of pulls.filter((p) => !p.draft)) closingRefs(pr.body).forEach((n) => inReview.add(n));

  const issues = (await github.paginate(github.rest.issues.listForRepo, { owner, repo, state: 'all', per_page: 100 }))
    .filter((i) => !i.pull_request);
  for (let issue of issues) {
    if (issue.state === 'open') {
      const names = issue.labels.map((l) => l.name);
      if (inReview.has(issue.number) && !names.includes('status: in review')) {
        issue = await setStatusLabel(issue, 'status: in review');
      } else if (!names.some((n) => STATUS_LABELS.includes(n))) {
        issue = await setStatusLabel(issue, 'status: open');
      }
    }
    await board.sync(issue);
  }
};

function columnFor(issue) {
  if (issue.state === 'closed') return 'Done';
  const names = issue.labels.map((l) => (typeof l === 'string' ? l : l.name));
  if (names.includes('status: in review')) return 'In Review';
  if (names.includes('status: in progress')) return 'In Progress';
  return 'Todo';
}

async function openBoard({ core }) {
  const token = process.env.PROJECT_TOKEN;
  const url = process.env.PROJECT_URL;
  const missing = [!token && 'secret PROJECT_TOKEN', !url && 'variable PROJECT_URL'].filter(Boolean);
  if (missing.length) {
    core.warning(`Board not updated: ${missing.join(' and ')} missing. Labels are still kept up to date.`);
    return { sync: async () => {} };
  }
  const match = url.match(/github\.com\/(users|orgs)\/([^/]+)\/projects\/(\d+)/);
  if (!match) {
    core.warning(`Board not updated: PROJECT_URL '${url}' is not a project address.`);
    return { sync: async () => {} };
  }
  const [, kind, login, number] = match;
  const owner = kind === 'users' ? 'user' : 'organization';
  const gql = graphqlClient(token);

  const data = await gql(
    `query($login: String!, $number: Int!) {
      ${owner}(login: $login) {
        projectV2(number: $number) {
          id
          field(name: "Status") { ... on ProjectV2SingleSelectField { id options { id name } } }
        }
      }
    }`,
    { login, number: Number(number) },
  );
  const project = data[owner]?.projectV2;
  if (!project?.field) {
    core.warning('Board not updated: project or its Status field not found.');
    return { sync: async () => {} };
  }
  const options = new Map(project.field.options.map((o) => [o.name.toLowerCase(), o.id]));
  if (!options.has('in review')) {
    core.warning("The board's Status field has no 'In Review' option; issues in review stay in 'In Progress'.");
  }

  return {
    async sync(issue) {
      let column = columnFor(issue);
      if (column === 'In Review' && !options.has('in review')) column = 'In Progress';
      const optionId = options.get(column.toLowerCase());
      if (!optionId) {
        core.warning(`#${issue.number}: the board has no '${column}' option.`);
        return;
      }
      const added = await gql(
        `mutation($project: ID!, $content: ID!) {
          addProjectV2ItemById(input: { projectId: $project, contentId: $content }) { item { id } }
        }`,
        { project: project.id, content: issue.node_id },
      );
      await gql(
        `mutation($project: ID!, $item: ID!, $field: ID!, $option: String!) {
          updateProjectV2ItemFieldValue(input: {
            projectId: $project, itemId: $item, fieldId: $field, value: { singleSelectOptionId: $option }
          }) { projectV2Item { id } }
        }`,
        { project: project.id, item: added.addProjectV2ItemById.item.id, field: project.field.id, option: optionId },
      );
      core.info(`#${issue.number}: board column ${column}`);
    },
  };
}

// GITHUB_TOKEN cannot reach Projects v2, so the board gets its own GraphQL client.
function graphqlClient(token) {
  return async (query, variables) => {
    const res = await fetch('https://api.github.com/graphql', {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ query, variables }),
    });
    const body = await res.json();
    if (!res.ok || body.errors) {
      throw new Error(`GraphQL request failed (${res.status}): ${JSON.stringify(body.errors || body)}`);
    }
    return body.data;
  };
}
