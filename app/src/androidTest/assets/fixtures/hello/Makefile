# Shared storage is mounted noexec, so the binary is built in Termux's home.
BIN := $(HOME)/.cache/code-editor-e2e/$(notdir $(CURDIR))/main

run: $(BIN)
	$(BIN)

$(BIN): main.cpp
	mkdir -p $(dir $@)
	clang++ -o $@ main.cpp

.PHONY: run
