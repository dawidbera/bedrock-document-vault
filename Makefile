.PHONY: help build test verify tf-validate lambda-build backend-build frontend-build local-up local-down clean

help:
	@echo "Targets: build, test, verify, tf-validate, lambda-build, backend-build, frontend-build, local-up, local-down, clean"

lambda-build:
	mvn -B -f lambda/pom.xml package

backend-build:
	mvn -B -f backend/pom.xml package

frontend-build:
	npm --prefix frontend run build

build: lambda-build backend-build frontend-build

test-lambda:
	mvn -B -f lambda/pom.xml test

test-backend:
	mvn -B -f backend/pom.xml test

test-frontend:
	npm --prefix frontend test -- --watch=false --browsers=ChromeHeadlessNoSandbox

tf-validate:
	terraform -chdir=infra fmt -check -recursive
	terraform -chdir=infra init -backend=false -input=false
	terraform -chdir=infra validate

test: test-lambda test-backend test-frontend

verify: test tf-validate

local-up:
	docker compose up -d

local-down:
	docker compose down

clean:
	mvn -B -f lambda/pom.xml clean
	mvn -B -f backend/pom.xml clean
	rm -rf frontend/dist
