.PHONY: setup up down test build test-integration
setup:
	python3 scripts/setup.py
up:
	docker compose up -d --build --wait
# Keeps the MySQL volume; this does not erase application data.
down:
	docker compose down
test:
	mvn -B -f backend/pom.xml verify
	npm --prefix frontend test
test-integration:
	python3 scripts/test_stack.py
build:
	npm --prefix frontend ci
	npm --prefix frontend run build
	mvn -B -f backend/pom.xml package
