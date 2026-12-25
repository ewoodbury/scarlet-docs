.PHONY: build serve check clean

PORT ?= 8000

build:
	python3 scripts/build.py

serve: build
	python3 -m http.server $(PORT)

check: build
	python3 scripts/check.py

clean:
	rm -rf docs index.html
