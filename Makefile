.PHONY: build serve check

PORT ?= 8000

build:
	python3 scripts/build.py

serve:
	python3 -m http.server $(PORT)

check:
	python3 scripts/build.py --check
	python3 scripts/check.py
