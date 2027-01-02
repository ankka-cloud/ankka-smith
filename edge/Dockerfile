# The edge: a process that calls out, listens on nothing and writes nothing.
#   docker build -t smith-edge edge
#   docker run --read-only --restart always --env-file <its settings> smith-edge
FROM ghcr.io/astral-sh/uv:0.9-python3.13-bookworm-slim AS build
WORKDIR /edge
ENV UV_LINK_MODE=copy UV_PYTHON_DOWNLOADS=never
COPY pyproject.toml uv.lock ./
COPY src src
# The stage is its tests' alone, and is not here.
RUN uv export --frozen --no-dev --no-emit-project -o wanted.txt \
  && uv venv /opt/edge \
  && uv pip install --python /opt/edge --require-hashes -r wanted.txt \
  && uv pip install --python /opt/edge --no-deps .

FROM python:3.13-slim-bookworm
COPY --from=build /opt/edge /opt/edge
# No home and no file of its own: what it knows of a meeting is gone with it.
RUN useradd --system --no-create-home --home-dir /nonexistent --shell /usr/sbin/nologin --uid 10001 edge
USER 10001
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
ENTRYPOINT ["/opt/edge/bin/smith-edge"]
