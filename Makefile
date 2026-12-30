.PHONY: build serve check check-examples clean

PORT ?= 8000

build:
	python3 scripts/build.py

serve:
	PORT=$(PORT) python3 scripts/serve.py

check: build
	python3 scripts/check.py

# Compiles every Scala and Java example. SCARLET is a checkout of ewoodbury/scarlet
# at the commit pinned in .github/workflows/examples.yml.
check-examples:
	python3 scripts/compile_examples.py --scarlet "$(SCARLET)"

clean:
	rm -rf docs index.html
