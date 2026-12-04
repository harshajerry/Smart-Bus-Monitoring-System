#!/usr/bin/env bash
# Loads backend-java/.env and starts the Spring Boot backend.   Usage: ./run.sh
set -e
cd "$(dirname "$0")"
if [ -f .env ]; then set -a; . ./.env; set +a; else echo "No .env file found: using the built-in demo defaults (not for real use)."; fi
exec mvn spring-boot:run
