// Keeps issue status labels in step with the pull requests that close them.
// Called by .github/workflows/issue-status.yml through actions/github-script.

const STATUS_LABELS = ['status: open', 'status: in progress', 'status: in review'];
const CLOSING_REF = /\b(?:close[sd]?|fix(?:e[sd])?|resolve[sd]?):?\s+#(\d+)\b/gi;

module.exports = async ({ github, context, core }) => {
  const { owner, repo } = context.repo;

  // Sets one status label and removes the others.
  async function setStatusLabel(issue, label) {
    const names = issue.labels.map((l) => (typeof l === 'string' ? l : l.name));
    for (const old of names.filter((n) => STATUS_LABELS.includes(n) && n !== label)) {
      await github.rest.issues.removeLabel({ owner, repo, issue_number: issue.number, name: old });
    }
    if (!names.includes(label)) {
      await github.rest.issues.addLabels({ owner, repo, issue_number: issue.number, labels: [label] });
    }
    core.info(`#${issue.number}: ${label}`);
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

  if (context.eventName === 'pull_request') {
    const pr = context.payload.pull_request;
    if (pr.head.repo?.full_name !== `${owner}/${repo}`) {
      core.notice('Pull request from a fork: its token cannot change issues. Set the labels by hand.');
      return;
    }
    for (const number of closingRefs(pr.body)) {
      const issue = await openIssue(number);
      if (!issue || issue.state !== 'open') continue;
      if (pr.state === 'open' && !pr.draft) {
        await setStatusLabel(issue, 'status: in review');
      } else if (!pr.merged) {
        // Closed without merge, or back to draft. A merge closes the issue itself.
        await setStatusLabel(issue, 'status: in progress');
      }
    }
    return;
  }

  // workflow_dispatch: bring every open issue up to date.
  const inReview = new Set();
  const pulls = await github.paginate(github.rest.pulls.list, { owner, repo, state: 'open', per_page: 100 });
  for (const pr of pulls.filter((p) => !p.draft)) closingRefs(pr.body).forEach((n) => inReview.add(n));

  const issues = (await github.paginate(github.rest.issues.listForRepo, { owner, repo, state: 'open', per_page: 100 }))
    .filter((i) => !i.pull_request);
  for (const issue of issues) {
    const names = issue.labels.map((l) => l.name);
    if (inReview.has(issue.number) && !names.includes('status: in review')) {
      await setStatusLabel(issue, 'status: in review');
    } else if (!names.some((n) => STATUS_LABELS.includes(n))) {
      await setStatusLabel(issue, 'status: open');
    }
  }
};
