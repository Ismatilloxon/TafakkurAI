# Project skills: sources

Installed 2026-12-23. Every file was read before install: no hidden Unicode, obfuscated code,
`curl | sh`, eval/exec payloads or prompt-injection text was found. Nothing was executed and no
dependencies were installed.

| Skill | Upstream | Revision | License |
|---|---|---|---|
| `app-store-submission` | https://www.productbuilder.net/skills/app-store-submission | page copy, 2026-12-23 | not stated |
| `app-store-optimization` | https://github.com/alirezarezvani/claude-code-aso-skill (`app-store-optimization/`) | `94148561f173a917b45f8fd125e3025fa25cba85` | MIT |
| `playstore-requirements` | https://github.com/crgeee/google-playstore-toolkit (`skills/playstore-requirements/`), listed as "Google Play Store Readiness" on mcpmarket.com | `888c2e1453d0eb4c0202c889e94ed017592d5202` | MIT |
| `store-screenshots` | https://github.com/LeeHueeng/store-screenshots (`store-screenshots/`), listed on skillsllm.com | `61740231ed2f1758d128dc249891b7c91e08beb9` | MIT |
| `shots` | https://github.com/hypersocialinc/shots (`skills/shots/`) | `d286879396843246ae06621f678842d2b547c7c5` | none stated |

## Local changes

- `app-store-submission`, `shots`: removed `allowed-tools` from the frontmatter. Upstream
  pre-approves unrestricted `Bash` (app-store-submission) and `Bash(node *)`, `Bash(npm *)`,
  `Bash(open *)`, `Bash(curl *)` (shots) while the skill runs. Without it, those commands go
  through the normal permission prompts.
- `app-store-optimization`: upstream ships the scripts as symlinks into its `aso_skill/` package.
  They are plain copies here, as upstream's own `scripts/materialize_compat.py` produces. The
  `aso_skill` CLI, agents, slash commands and templates from that repo are not included.
- All other files are byte-for-byte upstream.

## Runtime notes

- `shots` sends prompts and reference screenshots to OpenAI (`OPENAI_API_KEY`) or fal.ai
  (`FAL_KEY`, uploaded to fal storage), and optionally to SearchAPI (`SEARCHAPI_KEY`). On first use
  it runs `npm install` in its `scripts/` folder (openai, @fal-ai/client, sharp). Use demo data
  only: no real journal, health, finance or spiritual content in the screenshots.
- `store-screenshots` needs Python 3 with Pillow and works offline. Its instructions are in Korean.
- `app-store-optimization` scripts use only the Python standard library. `lib/itunes_api.py` calls
  Apple's public iTunes Search API.

## Known upstream issues

- `app-store-optimization` says the Google Play title limit is 50 characters. Google cut it to 30
  in 2021.
- `playstore-requirements` says apps must target API 34. Google raises the target API level every
  year; check https://developer.android.com/google/play/requirements/target-sdk.
- The Apple keyword field is 100 characters per `app-store-optimization` but 100 bytes per
  `app-store-submission`. If it is bytes, Cyrillic keywords (uz-Cyrl, ru) get about half the room.
  Check App Store Connect Help before writing localized keywords.

To update a skill: fetch it again from upstream, review it, then reapply the local changes above.
