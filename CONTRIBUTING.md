# Contributing to Chess Review

## Branches

| Branch | Role |
| --- | --- |
| `dev` | Where work happens. **All pull requests target `dev`.** |
| `main` | What was last released. Only the release pipeline writes to it. |
| `hotfix/*` | The maintainer's: a fix released on its own, made from `main` - see [docs/RELEASING.md](docs/RELEASING.md#hotfixes). |

```bash
git clone https://github.com/LhacenMed/ChessReview.git
cd ChessReview
git checkout dev
git config core.hooksPath scripts/hooks
./gradlew :app:assembleDebug
```

You do not need a signing key. `git config core.hooksPath scripts/hooks` turns on the commit hook: each message is checked
as you commit it, the same way CI checks a pull request's.

## Commit messages

Chess Review uses [Conventional Commits](https://www.conventionalcommits.org/):

```text
<type>(<scope>): <summary>
```

- **type**: `feat`, `fix`, `perf`, `refactor`, `style`, `build`, `ci`, `docs`, `chore`, `test`, `revert`
- **scope**: the area changed, usually the package: `engine`, `review`, `data`, `sound`, `capture`, `vision`, `ui`
- **summary**: imperative, lower case, no trailing period, under ~72 characters

Add a body when the reason for the change is not obvious from the summary.

### Changelog trailers

Chess Review's release notes are written by its commits. Every commit's subject is its line in the notes, under the [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) heading its type stands for: `feat` is Added, `fix` is Fixed, `perf`, `refactor` and `revert` are Changed - `feat(player): add a sleep timer` reads "Add a sleep timer.". `build`, `ci`, `docs`, `chore`, `test` and `style` are left out.

Where users deserve a better sentence than the subject, say it in [git trailers](https://git-scm.com/docs/git-interpret-trailers): `Key: value` lines closing the message, as its last paragraph, one per change. A commit's trailers take the place of its subject in the notes:

```text
fix(player): keep the queue in place when a track is removed

Removing a track re-sorted the queue from the top.

Fixes #123

Fixed: The queue no longer jumps to the top when a track is removed.
```

- **Keys**: `Added`, `Changed`, `Fixed`, `Removed`. Write the value for users, not for developers: what they will see, in a sentence.
- **Several changes**: one trailer each. A long one continues on the next line, indented.
- **No trailers** - the subject speaks for the commit, as above.
- **Last paragraph, trailers only**: git reads the trailers only if nothing else shares their paragraph. A line like `Fixes #123` among them hides them all, so the change is missing from the notes.
- **Issues**: `Fixes #123` (or `Closes`, `Resolves`) in the body, above the trailers. When a release ships the commit, the issue is told.

Every release's notes gather these from all the commits since the release before, so check your subject - or your trailers - read well on their own. The commit hook checks each message as you commit, and CI checks every pull request's: the subject's format, changelog lines git would not read, and a trailer the changelog does not read at all.

## Pull requests

1. Push your branch and open a pull request **against `dev`**.
2. Fill in the pull request template: what changed, why, how you tested it, and screenshots or a recording for UI changes.
3. Keep the branch up to date with `dev`. Rebase rather than merging `dev` into your branch.
4. Respond to review comments by pushing new commits to the same branch.

A pull request is merged when it builds, does what it says, has been tested, and fits the guidelines above.

## Releases

Releases are made by the maintainer, on GitHub Actions: [docs/RELEASING.md](docs/RELEASING.md). Contributors never bump
versions or edit `version.json` or `CHANGELOG.md`: the pipelines write them all, from the
[changelog trailers](#changelog-trailers).
