.PHONY: up down logs test loadtest clean

up:
	docker compose up --build -d

down:
	docker compose down -v

logs:
	docker compose logs -f backend

test:
	cd backend && mvn test

loadtest:
	k6 run loadtest/k6-flash-sale.js

clean:
	docker compose down -v --remove-orphans
