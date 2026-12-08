# Single entry point for the monorepo (SPEC §2).

.DEFAULT_GOAL := help
SHELL := bash
.SHELLFLAGS := -eu -o pipefail -c

SERVER_DIR := apps/server
WEB := @pomobros/web
MVNW := ./mvnw -ntp

.PHONY: help install hooks dev test e2e format build protocol

help: ## List the available targets
	@grep -E '^[a-zA-Z0-9_-]+:.*## ' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*## "}; {printf "  %-10s %s\n", $$1, $$2}'

install: ## Install the JS dependencies from the lockfile
	pnpm install --frozen-lockfile

hooks: ## Install the optional git hooks (commitlint on commit-msg)
	pnpm exec lefthook install

dev: ## Run the server (profile dev, :8080) and the web dev server (:5173) together; Ctrl+C stops both
	trap 'kill 0' EXIT; \
	(cd $(SERVER_DIR) && $(MVNW) spring-boot:run -Dspring-boot.run.profiles=dev) & \
	pnpm --filter $(WEB) run dev & \
	wait

test: ## Run every check: server (tests, ArchUnit, Spotless, JaCoCo) and JS packages (generated types, lint, typecheck, tests)
	cd $(SERVER_DIR) && $(MVNW) verify
	pnpm -r --if-present run check:generated
	pnpm -r --if-present run lint
	pnpm -r --if-present run typecheck
	pnpm -r --if-present run test

e2e: ## Build the jar with the SPA in mode e2e and run Playwright on it (profile e2e, :8090); ARGS='--project=chromium' passes options
	pnpm --filter $(WEB) run build:e2e
	cd $(SERVER_DIR) && $(MVNW) -DskipTests -Pspa package
	pnpm --filter $(WEB) run e2e $(ARGS)

format: ## Format the server code (Spotless) and the web code (Prettier)
	cd $(SERVER_DIR) && $(MVNW) spotless:apply
	pnpm --filter $(WEB) run format

build: ## Build the SPA and package it with the server into one jar (apps/server/target)
	pnpm --filter $(WEB) run build
	cd $(SERVER_DIR) && $(MVNW) -DskipTests -Pspa package

protocol: ## Regenerate the TypeScript types from the protocol JSON Schemas
	pnpm --filter @pomobros/protocol run generate
