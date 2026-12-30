.PHONY: build serve check clean api

PORT ?= 8000
SCARLET_DIR ?= ../scarlet

build:
	python3 scripts/build.py

serve:
	PORT=$(PORT) python3 scripts/serve.py

check: build
	python3 scripts/check.py

api:
	python3 scripts/scaladoc.py --scarlet-dir $(SCARLET_DIR)

clean:
	rm -rf docs index.html
