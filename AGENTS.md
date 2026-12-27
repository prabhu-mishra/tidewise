# Working rules

1. **Spec first.** Change `specs/` before changing behaviour. Every rule needs an example that can pass or fail.
2. **Tests next.** Turn those examples into tests in `core/src/commonTest`.
3. **Then code.** Keep it small and plain.
4. Run `./gradlew allTests` before every commit.
5. One finished piece per commit, with a short message that says what changed.

Read `specs/constitution.md` first. It overrides anything else here.

## Where things go

- `core/`: planning, text reading, repeats and storage format. No UI and no operating system code.
- `app/src/commonMain`: screens, theme and app state.
- `app/src/desktopMain`: the window, files and anything only a desktop has.
