# FlowPilot dashboard

React + Vite front end for FlowPilot: build workflows, set dependencies and retries, run them, and
watch every task's status, retries and output.

```bash
npm install
npm run dev        # http://localhost:5173, talks to the backend on http://localhost:8080
npm run lint
npm run build
```

Set `VITE_API_URL` to use a different backend (required for production builds). See the [main README](../README.md).
