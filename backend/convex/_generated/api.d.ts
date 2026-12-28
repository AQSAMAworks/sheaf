/* eslint-disable */
// As `npx convex dev` writes it; it writes it again whenever it runs.
import type { ApiFromModules, FilterApi, FunctionReference } from "convex/server";
import type * as crons from "../crons.js";
import type * as feedback from "../feedback.js";
import type * as github from "../github.js";
import type * as http from "../http.js";

declare const fullApi: ApiFromModules<{ crons: typeof crons; feedback: typeof feedback; github: typeof github; http: typeof http }>;
export declare const api: FilterApi<typeof fullApi, FunctionReference<any, "public">>;
export declare const internal: FilterApi<typeof fullApi, FunctionReference<any, "internal">>;
