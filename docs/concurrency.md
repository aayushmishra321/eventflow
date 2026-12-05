# Concurrency and scheduling

- A fixed set of 256 lock stripes maps topic IDs to locks. Publish admission, subscription changes and deactivation take the same stripe for a topic while reading or writing membership. Distinct topics can share a stripe, and stripes avoid a lock map that grows with the number of topics. No topic lock or database transaction is held while sending over the network.
- The dispatch queue bounds the combined count of work items being prepared, waiting or executing. Saturation returns HTTP 503 before writing the message. A failed publication releases its reservation. Graceful shutdown stops accepting new work and makes a bounded attempt to drain accepted work.
- The default scheduling policy selects high-priority waiting work first. Equal ranks use queue insertion order. Once the aging threshold is reached, a waiting item ranks ahead of new urgent work. The FIFO policy ignores priority. Workers can finish out of order, and reconnect and transport recovery can change arrival order.
- The in-process socket registry atomically replaces a subscriber's active observer. Comparing observers on disconnect prevents an old socket from clearing a replacement. Subscription identity and current topic activity are checked before realtime delivery, but a socket send already in progress may finish after unsubscribe or deactivation.
- The in-flight map allows one realtime attempt per delivery ID within the process. Acknowledgment waits for a pending send to finish before recording success. A compare-and-set status update protects repeat acknowledgments in the PostgreSQL profile. Socket writes are serialized per physical connection by the transport adapter.
- Queue depth, worker use, and capacity are Micrometer gauges. A hard shutdown can discard queued task objects. PostgreSQL keeps the delivery records, which the recovery workers use to resume eligible sends.

| Property | Default | Purpose |
| --- | --- | --- |
| `eventflow.dispatch.capacity` | 256 | Maximum reserved, waiting and active publications |
| `eventflow.dispatch.workers` | 2 | Dispatch workers |
| `eventflow.dispatch.policy` | `aging-priority` | Choose `aging-priority` or `fifo` |
| `eventflow.dispatch.aging` | `5s` | Promote waiting items after this interval |
| `eventflow.dispatch.shutdown-timeout` | `20s` | Time allowed for draining on shutdown |
