.PHONY: help up down restart ps logs

help:
	@echo "make up         start every service in docker-compose.yml"
	@echo "make down       stop and remove the containers (volumes kept)"
	@echo "make restart    down, then up"
	@echo "make ps         list containers"
	@echo "make logs       follow logs of every service (s=<service> for one)"

up:
	docker compose up -d --build

down:
	docker compose down

restart: down up

ps:
	docker compose ps

logs:
	docker compose logs -f $(s)
