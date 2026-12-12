# Pilot config (not applied)

Nothing in this directory has been sent to a host. Do not create accounts from these files.

`pilot.env.example` lists the variables the server process needs. Copy it only on the host, fill real values there, and do not commit the copy.

Checked 2026-12-12, not assumed:

- Render free web service: spins down after 15 minutes without an HTTP request or a WebSocket message. Spin-up is about one minute. 750 free instance hours per workspace per month. Free Render Postgres expires 30 days after creation and is 1 GB. Source: https://render.com/docs/free
- Neon free Postgres, docs dated 2026-12-11: 1 GB storage per project, 100 CU-hours per project per month, compute scales to zero after 5 minutes, 5 GB public transfer per project per month. Exceeding compute or transfer suspends the compute until the next period. Source: https://neon.com/docs/introduction/plans
- Cloudflare Pages free, limits page: static requests are not metered; 500 builds per month; 20,000 files; 25 MiB per file. Do not put the WebSocket server on Pages. Source: https://developers.cloudflare.com/pages/platform/limits/

The suggested pilot is: Neon for Postgres, Render free web service for the server (expect sleep), Cloudflare Pages for the Console static build only. Paying customers need an always-on instance. See `docs/runbook.md`.
