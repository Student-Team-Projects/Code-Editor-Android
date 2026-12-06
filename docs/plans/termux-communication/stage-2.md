
# Stage 2 - Integrated Terminal

Let's add a very simple terminal emulator. It should only have the most basic functionalities.

UX:
- There should be a button that would allow to toggle between the editor and the emulator.
- It should consist of two basic components:
    - View of the previous outputs and inputs.
    - Text input that allows to send a command.
        - Accept button.
        - Arrows buttons to repeat one of the last commands.

Terminal interface:
- For now, the SSH session is local to a view that created it. It should be a singleton.
- Let's keep the test termux connection screen.
    - It should now manage the singleton instead.
    - It should now expose an option to generate an ssh key instead of only login via password.

Debugging:
- There should be an android emulator with Termux and sshd installed and running, so an agent might debug themselves.
