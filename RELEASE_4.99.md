# RYZOD 4.99

- Live tune and refill recovery changes carried forward from the 4.99 playback candidate.
- Stream health shows individual HLS trial-copy requests, received and delivered bytes, used segments, and verified repairs when supported.
- Settings includes an on-demand 60-second connection test for Google, Cloudflare, your configured IPTV origin, and an optional locally saved custom server (test it alone or with the defaults).
- Separately reports ICMP replies/loss, TCP connect latency/failures, HTTP HEAD status replies/failures, jitter, and available Wi-Fi signal. Copy a report without provider addresses, playlist URLs, or login credentials.
- A connection test does not open a TV stream. ICMP filtering and HTTP responses do not establish the cause of playback problems.
