# Agent instructions

- Personal repo with no code review. Commit and push straight to `main`; do not create branches or pull requests.
- Releases for the phone are built by `thinh-ng/pipelines` (private), started by the owner. A push releases nothing.
- The phone runs the pipeline build, signed with its own key. A build made here has another signature and does not
  install over it. Ask the owner before uninstalling the app.
- [docs/README.md](docs/README.md) lists the docs. Update the doc a change affects in the same commit.
