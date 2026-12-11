# =============================================================================
# python.Dockerfile — template for Python web apps (Django, FastAPI, Flask, plain)
#
# Build args:
#   PYTHON_VERSION  default 3.12
#   START_COMMAND   how to start the app. The library guesses it:
#                     Django  -> gunicorn --bind 0.0.0.0:8000 <project>.wsgi
#                     FastAPI -> uvicorn main:app --host 0.0.0.0 --port 8000
#                     Flask   -> gunicorn --bind 0.0.0.0:8000 app:app
#                   Override with overrides: [<app>: [startCommand: '...']]
#
# Runtime: listens on 8000, runs as the unprivileged "appuser" user.
# =============================================================================
ARG PYTHON_VERSION=3.12
FROM python:${PYTHON_VERSION}-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1
WORKDIR /app

# Dependencies first (cached layer), then the source code.
COPY requirements*.txt pyproject.toml* ./
RUN if [ -f requirements.txt ]; then pip install -r requirements.txt; fi
COPY . .
RUN if [ ! -f requirements.txt ] && [ -f pyproject.toml ]; then pip install .; fi

ARG START_COMMAND="python main.py"
ENV START_COMMAND=${START_COMMAND}
# Make sure the server named in START_COMMAND is installed, even if the
# project forgot to list it in requirements.txt.
RUN case "$START_COMMAND" in \
      gunicorn*) pip install gunicorn ;; \
      uvicorn*)  pip install uvicorn ;; \
    esac

RUN useradd --create-home appuser
USER appuser
EXPOSE 8000
CMD ["sh", "-c", "exec $START_COMMAND"]
