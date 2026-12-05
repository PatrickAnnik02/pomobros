# Single entry point for the monorepo (SPEC §2).
# dev, e2e and build (and the web half of test and format) are added together with the web app.

.DEFAULT_GOAL := help
SHELL := bash
.SHELLFLAGS := -eu -o pipefail -c

SERVER_DIR := apps/server
MVNW := ./mvnw -ntp

.PHONY: help install hooks test format protocol

help: ## List the available targets
	@grep -E '^[a-zA-Z_-]+:.*## ' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*## "}; {printf "  %-10s %s\n", $$1, $$2}'

install: ## Install the JS dependencies from the lockfile
	pnpm install --frozen-lockfile

hooks: ## Install the optional git hooks (commitlint on commit-msg)
	pnpm exec lefthook install

test: ## Run every check: server (tests, ArchUnit, Spotless, JaCoCo) and JS packages (generated types, typecheck, tests)
	cd $(SERVER_DIR) && $(MVNW) verify
	pnpm -r --if-present run check:generated
	pnpm -r --if-present run typecheck
	pnpm -r --if-present run test

format: ## Format the server code (Spotless)
	cd $(SERVER_DIR) && $(MVNW) spotless:apply

protocol: ## Regenerate the TypeScript types from the protocol JSON Schemas
	pnpm --filter @pomobros/protocol run generate
