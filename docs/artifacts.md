# The artifact store

The workflows of all AQSAMAworks repositories keep what they build on Cloudflare instead of in GitHub's artifacts. The
free plan of GitHub gives the whole organization 500 MB, and an upload past it fails a run whose tests all passed.

```sh
python3 -B scripts/artifacts.py put apk out/app.apk                     # a day, linked from the run's page
python3 -B scripts/artifacts.py put reports --zip reports.zip '**/build/reports/' --hours 72 --optional
python3 -B scripts/artifacts.py put unsigned out/unsigned --hours 6 --quiet   # for a later job of the run
python3 -B scripts/artifacts.py get unsigned --to out/unsigned
```

A job needs `id-token: write` and nothing else. `scripts/artifacts.py` and `scripts/test_artifacts.py` are the same
files in sheaf, curiosity, zero, Black-Android and FAndroidTerminal: change them in all five.

## How it works

- `tools/artifact-store` is a Worker, `artifacts.a7m3dqa.workers.dev`. Each artifact is a SQLite Durable Object, whose
  alarm erases it when its time is up. R2 would do as well, but it needs a payment card on the account.
- No repository holds a secret. GitHub signs a token that says which run asks; the Worker checks the signature, takes
  runs of this organization only, lets a run write only under its own number, and read only what its repository kept.
- People download with the link on the run's page. It holds a random key and needs no sign-in, so whoever has the link
  has the file until it expires. A fork's pull request gets no token and keeps nothing.
- The free plan holds 5 GB at a time and takes 100,000 requests a day. A file may be of any size below that; it is sent
  in parts of 64 MB.

## Changing the Worker

```sh
cd tools/artifact-store
npm ci
node --test test/*.mjs
npx cf deploy        # signed in to the account in cloudflare.config.ts
```
