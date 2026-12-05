# Monitoring

The React console is packaged at `/dashboard/index.html` in Docker. The administrator view polls `GET /api/system`, delivery history, subscriber presence, and the dead-letter queue. The subscriber view uses a WebSocket for live delivery and the REST acknowledgement API. Throughput and latency charts plot a rolling window of samples from the application.

Actuator includes application and dispatch worker health and checks PostgreSQL when that profile is active. Prometheus scrapes `/actuator/prometheus` with a dedicated bearer token in the secure profile. The token is separate from the JWT signing key. The Grafana data source and dashboard are provisioned from `ops/grafana/`.

| Signal | Meaning |
| --- | --- |
| Published, delivered, acknowledged, retries and failed | Counts derived from retained records. Retention and manual retry budget resets can reduce these values. |
| Pending | Pending, processing and scheduled retry records, including offline subscribers. |
| Throughput | Successful completions in the past 60 seconds divided by 60. |
| Latency | Elapsed time from publication to a successful transport attempt for the latest 1,000 completions. It includes offline waiting, queuing and retries. |
| Queue depth and utilization | Current waiting publications, reserved capacity limit, and active workers. |
| Sockets | Number of current subscriber connections. |

Set `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs` for JSON console output. Set `LOGGING_LEVEL_COM_EVENTFLOW_SERVICE=DEBUG` to include acceptance events with message ID, topic ID and correlation ID. Message bodies, credentials, tokens and subscriber emails are excluded from those acceptance events.
