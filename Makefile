DB_CONTAINER := macromeal-db
DB_NAME      := macromeal
DB_USER      := macromeal

.PHONY: help db up down logs migrate verify test reset psql

help:              ## show this help
	@grep -E '^[a-zA-Z_-]+:.*?## ' $(MAKEFILE_LIST) | awk 'BEGIN{FS=":.*?## "};{printf "  %-10s %s\n", $$1, $$2}'

db:                ## start only Postgres (the usual local setup)
	docker compose up -d db

up:                ## start the whole stack in containers
	docker compose --profile full up --build -d

down:              ## stop everything, keep the data volume
	docker compose --profile full down

reset:             ## stop everything and DESTROY the database volume
	docker compose --profile full down -v

logs:              ## tail the api logs
	docker compose logs -f api

migrate:           ## apply migrations with Flyway via the app
	cd backend && mvn spring-boot:run -Dspring-boot.run.arguments=--spring.flyway.enabled=true

verify:            ## run the schema constraint + resolver checks against the running db
	docker exec -i $(DB_CONTAINER) psql -U $(DB_USER) -d $(DB_NAME) < docs/verify_schema.sql

test:              ## run the backend test suite
	cd backend && mvn test

psql:              ## open a psql shell
	docker exec -it $(DB_CONTAINER) psql -U $(DB_USER) -d $(DB_NAME)
