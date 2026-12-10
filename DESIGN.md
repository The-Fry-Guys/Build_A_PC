---
name: Build A PC
description: Parts Bench for browsing, editing, and reopening builds.
colors:
  canvas: "#eef2f8"
  surface: "#ffffff"
  panel: "#f7f9fc"
  ink: "#15233d"
  muted: "#475873"
  line: "#cbd6e6"
  cobalt: "#204bd4"
  cobalt-tint: "#e9efff"
  navy: "#152745"
  on-navy: "#d7e4ff"
  danger: "#a32322"
  danger-tint: "#fff1ef"
  warning: "#795003"
  warning-tint: "#fff5df"
  success: "#116349"
  success-tint: "#e9f6ef"
rounded:
  control: "6px"
  panel: "8px"
components:
  primary-action:
    backgroundColor: "{colors.cobalt}"
    textColor: "{colors.surface}"
    rounded: "{rounded.control}"
  build-summary:
    backgroundColor: "{colors.navy}"
    textColor: "{colors.surface}"
    rounded: "{rounded.panel}"
---

# Design System: Build A PC

## Overview

**Creative North Star: “Parts Bench”**

A compact workspace for comparing prices, tracking spend, and tracing a
compatibility result back to the parts it affects. The same palette and control styles carry through sign-in, the build workflow,
Profile, Community, reviews, and Admin.

## Colors

Use cobalt for primary actions and selected filters. Use navy to frame navigation
and the persistent build summary. Compatibility results pair text with state
colors so the meaning stays clear without color.

## Typography

Use strong 29 px page headings, 15 px part names, and 12–14 px labels.
Use tabular figures for prices, quantities, and totals.

## Layout

Cap the work area at 1280 px. At 880 px and wider, align catalog rows by name,
category, and price. Use a left filter column on Parts and a right summary on
My Build. At narrower widths, give the list the full width and put price and
spec controls behind Filters. Keep build spending and save actions in the
footer while selected parts scroll. Saved Builds aligns the name, total, budget,
and open action on desktop. On phones, stack the name and creation date above
the amounts and action. Use narrower reading widths for the profile and
review forms. Group admin row actions horizontally and let them wrap.

## Components

- Use numbered check labels on affected parts and in the compatibility panel.
  Keep the reason, involved parts, and supporting evidence in that panel.
- Show the budget and remaining amount beside the build total. Identify totals
  based on listed prices when any part lacks a price.
- Use dividers between rows. Reserve the strongest blue treatment for adding a
  part or saving a build.

- Keep a visible label for every form field. Give the web rating control 44 px
  targets and a visible focus outline.
