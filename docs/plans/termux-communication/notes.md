
The Code-Editor-Android project is very similar to <https://github.com/acode-foundation/acode> in concept, so we would be inspired by it, when implementing features.

The following tool seems nice to adopt as a communication layer between the app and Termux: <https://github.com/bajrangCoder/acodex_server>. Do we need to modify the repo in any way?

The plan isn't to implement a terminal emulator as it is quite of a complicated task. The minimum plan is to be able to execute some specific commands like compilation of C++ programs for example.

First requirement is to create a client for the server in Kotlin in the app. Then we need a simple activity that would allow to test whether the communication actually works. When it is in place, it is possible to implement some basic IDE functionalities on top of that. The simplest one is compilation. Implementing some basic LSP functionalities like showing errors or inline suggestions would be nice, but it is quite non-trivial.

The suggested server is probably not necessary as it probably doesn't do anything qualitatively different than an ssh server. OpenSSH probably already has a ready-to-use Android library.
