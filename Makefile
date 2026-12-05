# Single entry point for the monorepo (SPEC §2).
# The web and protocol targets (and the web half of dev/test) are added together with those packages.

.DEFAULT_GOAL := help
SHELL := bash
.SHELLFLAGS := -eu -o pipefail -c

SERVER_DIR := apps/server
MVNW := ./mvnw -ntp

.PHONY: help install hooks test format

help: ## List the available targets
	@grep -E '^[a-zA-Z_-]+:.*## ' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*## "}; {printf "  %-10s %s\n", $$1, $$2}'

install: ## Install the JS tooling from the lockfile
	pnpm install --frozen-lockfile

hooks: ## Install the optional git hooks (commitlint on commit-msg)
	pnpm exec lefthook install

test: ## Run every check: server tests, ArchUnit, Spotless and JaCoCo
	cd $(SERVER_DIR) && $(MVNW) verify

format: ## Format the server code (Spotless)
	cd $(SERVER_DIR) && $(MVNW) spotless:apply
