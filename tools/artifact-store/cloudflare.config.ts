import { bindings, defineConfig, exports } from "cf/config";

export default defineConfig({
  accountId: "4e071e94263946b9f4166fc70742f188",
  worker: {
    name: "artifacts",
    compatibilityDate: "2026-12-01",
    entrypoint: "src/index.js",
    workersDev: true,
    previewUrls: false,
    env: {
      // What scripts/artifacts.py asks GitHub to sign its token for, and the organization whose runs may write.
      AUDIENCE: bindings.text("aqsamaworks-artifacts"),
      OWNER_ID: bindings.text("351313528"),
    },
    exports: { Artifact: exports.durableObject({ storage: "sqlite" }) },
  },
});
