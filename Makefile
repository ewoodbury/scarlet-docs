.PHONY: build serve check clean

PORT ?= 8000

build:
	python3 scripts/build.py

serve:
	PORT=$(PORT) python3 scripts/serve.py

check: build
	python3 scripts/check.py

clean:
	rm -rf docs index.html
