// SPDX-License-Identifier: GPL-3.0-or-later
import { cronJobs } from "convex/server";
import { internal } from "./_generated/api";

const crons = cronJobs();
crons.interval("tidy", { hours: 6 }, internal.feedback.tidy, {});
export default crons;
