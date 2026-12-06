
# Stage 1 of Termux Communication

The goal is to demonstrate that communication is possible. The simplest solution is to create a simple activity in which it would be possible to establish a connection and execute a desired command. Maybe cd into the desired directory.

## Code structure
Termux should be accessible through the app through an interface that hides whether it is OpenSSH, axs, etc..

The app references the specific implementation only when doing non-generalizable operations such as configuration for example.
