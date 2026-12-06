
# Testing Strategy

The general point of testing, philosophy in this project and priorities are described here. All other AI-generated files should be a realisation of the strategy.

## E2E
The most important check is that it is possible to execute a standard programming workflow. It should include of the following:
- Create new project and open an existing one
- Write C++ console app and Makefile
- Compile and run it

It is the most basic test. Ideally all features should be tested in appropriate tests.

### Fully automated
Ideally all E2E tests should be performed automated via the Android framework.

### Quasi automated
If there are important app properties that can't be verified via an E2E framework, they must be verified in a different way.

Important checks can be documented in MarkDown. An agent should try to perform them manually. If a check requires a human interaction, it should be documented that it needs to be fully manual.

### Environment preparations
Some tests need the Android system to be prepared properly. It may include configuring Termux and creating example projects to test against.

This kind of prerequisites need to be documented (in this directory).

A test might require specific files to be copied to a device (e.g. to see how the app behaves on a project with multiple files that might be long). TODO I'm not sure whether to store them in the notes directory or in the project itself. If only "quasi automated" tests need such files, it is enough to store them in the notes directory. If "fully automated" tests leverage those too, they need to be located in the project, so that the automated tests are possibly self-contained and "just work" after running them.

## Unit tests
If a module is testable in a unit test, it needs to be done.

New modules and the ones that are being refactored, need to be designed with unit testability in mind.

## Tests execution time vs robustness
It should be possible to execute all tests (fully/quasi-automated E2E, unit tests) in a reasonable time (e.g. 2 minutes).

Some specifics:
- If it is needed, it is good if there are many unit tests, because they are usually fast to execute.
- There shouldn't be too many quasi-automated E2E tests, because they are expensive to execute.
    - If there are things that need to be verified by a human, it is important that there are only a few of them, because otherwise it is unfeasible to check them.

If the limit on the amount of tests and their execution time causes problems, split some tests into "smoke" and "extended" categories. Ideally, **put effort into making tests high quality and well-chosen**, so that the amount of tests is low, they are short, fast and cheap to execute.
