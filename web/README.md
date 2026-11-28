# FinRisk web app

React 19 + Vite + TypeScript + Tailwind 4 + shadcn/ui. The API contract is `../docs/openapi/finrisk.yaml`; the page plan is `../docs/frontend/plan.md`.

```bash
cp .env.example .env     # VITE_USE_MOCKS=true serves placeholder data for every endpoint
npm install
npm run dev
```

| Script | What it does |
|---|---|
| `npm run gen:api` | Regenerates `src/api/schema.d.ts` (openapi-typescript) and `src/api/zod/zod.gen.ts` (Zod) from the spec. Run it after every spec change. |
| `npm run typecheck` | `tsc -b` |
| `npm run build` | Typecheck and production build |

- Call the API only through `$api` (`src/api/query.ts`): `$api.useQuery('get', '/api/v1/accounts')`. Paths, params and bodies are type-checked against the spec.
- Placeholder data lives in `src/mocks/` (MSW handlers, resolved in-process, no service worker). `VITE_USE_MOCKS=false` switches all of it off; requests without a handler always go to the real API.
- Use the generated Zod schemas (`src/api/zod/zod.gen.ts`) for form validation with react-hook-form.
- The generators run through `npx` with TypeScript 5 pinned, because they need the TypeScript 5 compiler API and the app uses TypeScript 7.
