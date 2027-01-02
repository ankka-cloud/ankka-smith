# Thin wrappers: every recipe is one command, and everything works without `just`.

# Enable the commit hooks once per clone.
hooks:
    git config core.hooksPath .githooks

# The living features, the glossary and the spec that names them.
check:
    uvx --from "git+https://github.com/thinkmorestupidless/speckit-bdd@v0.2.0#subdirectory=checker" speckit-bdd check --root . --glossary GLOSSARY.md --features features --specs specs

# Every scenario against the whole service. Needs Docker, and `uv` for the scene suite.
service:
    cd service && sbt -batch scalafmtCheckAll scalafmtSbtCheck test

# The stage's own tests.
stage:
    cd stage && uv run ruff check && uv run pytest

# The edge's own tests. The venue they join is the stage's stand-in.
edge:
    cd edge && uv run ruff check && uv run pytest

# Some edges beside a service on this machine, each started again when its meeting is over.
edges count="2":
    local/edges.sh {{count}}
