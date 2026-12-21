.PHONY: serve check

PORT ?= 8000

serve:
	python3 -m http.server $(PORT)

check:
	python3 scripts/check.py
