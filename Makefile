# Single entry point for the monorepo (SPEC §2).
# The server and web targets (dev, test, e2e, build, protocol) are added together with those apps.

.DEFAULT_GOAL := help
SHELL := bash
.SHELLFLAGS := -eu -o pipefail -c

.PHONY: help install hooks

help: ## List the available targets
	@grep -E '^[a-zA-Z_-]+:.*## ' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*## "}; {printf "  %-10s %s\n", $$1, $$2}'

install: ## Install the JS tooling from the lockfile
	pnpm install --frozen-lockfile

hooks: ## Install the optional git hooks (commitlint on commit-msg)
	pnpm exec lefthook install
