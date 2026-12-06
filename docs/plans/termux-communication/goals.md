
# Goals of Termux Communication

The app is meant to be a minimalistic IDE. It should have the following features related to Termux:
* Execute build commands (e.g. C++ compiler, Make, etc.)
* Run the program (a compiled one or a Python/Shell script)
* View output of those commands.
    * It is worth considering to interpret the output, so for example errors are shown in code.

The following are out of scope:
* LSP
    * It is too complex.
