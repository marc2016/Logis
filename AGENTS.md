# AGENTS.md

Rules for people and agents working on Logis. GitHub issues are the to-do list, so everyone
sees who works on what. Every task is one issue, one branch and one pull request; the pull
request closes the issue when it merges.

These rules apply to every task that changes code or docs. Questions, reviews and work
without changes need no issue.

## Labels

| State       | Label                 | Meaning                                    |
| ----------- | --------------------- | ------------------------------------------ |
| Open        | `status: open`        | Nobody is assigned                         |
| In progress | `status: in progress` | The person working on it is assigned       |
| In review   | `status: in review`   | An open, non-draft pull request closes it  |
| Done        | (issue closed)        | Usually closed by merging the pull request |

Every issue also has exactly one area label:

- `area: core`: platform core (sign-in, users, module registry, properties, ledger, documents, app shell)
- `area: vacationrental`: the vacation rental module
- `area: longtermrental`: the long-term rental module
- `area: release`: CI, build, deployment, process

Defects also get `bug`.

The `Issue status` workflow sets `status: in review` when a pull request with `Closes #<n>` is
opened, and `status: in progress` again when it is closed without merge or turned into a draft.
Pull requests from forks cannot change issues; set their labels by hand.

## Working on a task

1. **Look first.** Search the open issues for the task:
   ```bash
   gh api -X GET search/issues -f q='repo:marc2016/Logis is:issue is:open <keywords>'
   gh api 'repos/marc2016/Logis/issues?state=open&per_page=100'
   ```
2. **If someone already works on it** (`status: in progress` or `status: in review`), stop and
   tell your person who is assigned and which branch or pull request is linked. Do not work in
   parallel unless your person says so explicitly.
3. **If there is no issue, create one:** short title, one or two sentences on what and why,
   one area label and `status: open`. Follow the test data rules in `CLAUDE.md`: no real
   names, addresses, amounts or booking numbers in issues either.
4. **When starting, set it in progress:** swap the label, assign yourself and leave a comment
   with the branch (and the OpenSpec change, see below).
   ```bash
   gh api -X DELETE 'repos/marc2016/Logis/issues/<n>/labels/status:%20open'
   gh api repos/marc2016/Logis/issues/<n>/labels -f 'labels[]=status: in progress'
   gh api repos/marc2016/Logis/issues/<n>/assignees -f 'assignees[]=<login>'
   ```
   The login is the one the session acts as: `gh api user --jq .login`.
5. **One branch per issue**, from the current `main`, named after the issue:
   `<n>-<issue-title-in-kebab-case>`, for example `42-export-as-pdf`. No names made up by the
   session; if the agent's environment prescribes another name, ask before pushing.
6. **Link the work.** Commit messages are short one-line summaries ending with the issue, for
   example `Add PDF export (#42)`. The pull request contains `Closes #<n>`, so the merge
   closes the issue.
7. **Stopping without finishing:** leave a comment with what is done and what is missing, and
   set the label back to `status: open` if nobody continues.
8. **New ideas along the way** become new issues with `status: open` instead of being done on
   the side.

## OpenSpec changes and issues

Features are planned as OpenSpec changes (`openspec/changes/<name>/`). A change and its issue
point at each other.

| Step                  | What happens on the issue                                                   |
| --------------------- | --------------------------------------------------------------------------- |
| Before proposing      | Find or create the issue (steps 1–3)                                        |
| Propose the change    | `status: in progress`, assign, comment with links to the change and branch  |
| `proposal.md`         | Names the issue as `Issue: #<n>` within its first ten lines                 |
| Apply                 | Commits reference `#<n>`                                                    |
| Archive + PR          | The pull request says `Closes #<n>`; the merge closes the issue             |

Start comment, so the issue leads to the plan while the work is going on:

```bash
gh api repos/marc2016/Logis/issues/<n>/comments -f body='Started as the change [`<name>`](https://github.com/marc2016/Logis/tree/<branch>/openspec/changes/<name>) on branch `<branch>`.'
```

If a change covers several issues, write `Issue: #<n>, #<m>` and close each one in the pull
request. Small fixes may go without a change, but never without an issue.

The `OpenSpec issue links` check enforces this on every push and pull request. It fails when

- an active change names no issue in the first ten lines of `proposal.md`, or names a number
  that is not an issue (for example a pull request),
- a pull request archives a change but does not close its issues with `Closes #<n>`.

Run it locally before pushing:

```bash
.github/scripts/check-openspec-issues.sh                    # looks numbers up with gh
.github/scripts/check-openspec-issues.sh --offline          # format only
.github/scripts/check-openspec-issues.sh --base origin/main --pr-body body.md
```

Changes archived before this rule was introduced are not checked. If `main` moves while the
check runs, it can fail on a stale base commit; merge `main` into the branch and push again.
