# Final submission checklist — 13 December 2026, 23:59 ICT

The project brief requires the final report and demo package by this time. Graded documents, slides, presentation and demo must be in **English**. This checklist is factual: unchecked items are not implied to exist.

| Deliverable | Repository starting point | Status / team action |
|---|---|---|
| Final report PDF with requirements trace, architecture, implementation, advanced evaluation, tests, deployment, limits and contributions | [English draft](FINAL_REPORT.md) | **Open:** team review, factual contributions, figures and PDF export. |
| Source release and installation guide | [Guide](INSTALL_AND_DEMO.md) | **Open:** record final commit/tag and test clean reproduction (Flyway V1–V23). |
| Public production deployment | Compose/Dockerfiles | **Open:** provide URL, HTTPS and external access check. |
| Safe demo accounts for learner, course owner and ADMIN | Optional admin seed and registration | **Open:** create verified accounts and share credentials securely outside Git. |
| Sample data, API specification, architecture/data model | [Current map](ARCHITECTURE_AND_API.md), [schema summary](DATA_MODEL.md), [API reference](../api/API_REFERENCE.md) (91 endpoints), `docs/data-model/*.md`, `scripts/seed-demo/README.md` | **Partial:** API reference and per-module data models exist; **Open:** run the seed on the demo database and check `ERD_final.png` against V23. |
| Test plan, results and automated evidence | [Current test report](../qa/TEST_REPORT.md) | **Partial:** 21 Dec 2026: 1,255 backend tests passed (uncommitted branch `chore/readme-and-fixes`); 12 Dec 2026: 1,244 backend tests passed, Playwright core 11, UI 3 and PWA 1 passed; Lighthouse/performance and screen-reader evidence remain open. Check that the test report matches these figures. |
| Advanced-component evidence | [Evaluation protocol](ADVANCED_EVALUATION.md) | **Partial:** PWA shell, offline practice and lesson storage implemented; real-backend offline measurements and install evidence remain open. |
| English slides and timed demo script | [Draft script and slide outline](DEMO_SCRIPT.md) | **Open:** prepare actual slides, run rehearsals, assign speakers; backup video optional. |
| Weekly progress Google Doc with issues, PRs, commits and contributions | Team-owned external document | **Open:** verify access permissions and factual per-member contributions. |
| Final submission email | Brief section 10.7 | **Open:** group leader sends `DATH-261-FINAL-<Group>-<Leader>` with all verified links. |

The source repository cannot supply production URLs, private credentials, slides or the team's contribution log by inference. Keep these values in the secure handover package, then check every link from an evaluator-equivalent account before submission.
