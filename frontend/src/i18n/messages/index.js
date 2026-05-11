import { commonMessages } from "./common.js";
import { dialogMessages } from "./dialog.js";
import { reviewMessages } from "./review.js";
import { marketMessages } from "./market.js";

function mergeLocale(locale) {
  return {
    ...(commonMessages[locale] || {}),
    ...(dialogMessages[locale] || {}),
    ...(reviewMessages[locale] || {}),
    ...(marketMessages[locale] || {}),
  };
}

export const messages = {
  "zh-CN": mergeLocale("zh-CN"),
  "en-US": mergeLocale("en-US"),
};
