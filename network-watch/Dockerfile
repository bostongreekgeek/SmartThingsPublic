FROM python:3.12-slim
# nmap is used for the ARP device scan
RUN apt-get update && apt-get install -y --no-install-recommends nmap tzdata \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY netwatch /app/netwatch
ENV PYTHONUNBUFFERED=1
CMD ["python", "-m", "netwatch", "run"]
