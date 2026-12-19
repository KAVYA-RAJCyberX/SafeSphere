FROM python:3.11-slim

WORKDIR /app
RUN groupadd -r safesphere && useradd -r -g safesphere -d /app safesphere

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY . .
RUN chown -R safesphere:safesphere /app
USER safesphere

ENV PYTHONPATH=/app
CMD ["python", "-c", "import time; print('SafeSphere edge-agent running (outbound only)'); time.sleep(3600)"]
