// Original teaching material written for LearnAnywhere. No external media, personal data, or licensed text.
export const categories = [
  { title: 'Data & Analytics', description: 'Practical ways to collect, query, and interpret data.' },
  { title: 'Web Development', description: 'How web applications communicate and stay reliable.' },
  { title: 'Inclusive Design', description: 'Interfaces that work for people with different abilities and devices.' },
  { title: 'Software Engineering', description: 'Version control, modular architecture, testing, and collaborative workflows.' },
  { title: 'Cloud & DevOps', description: 'Containerization, environment configuration, and reproducible deployments.' },
  { title: 'Computer Science', description: 'Core data structures, algorithmic reasoning, and complexity trade-offs.' },
  { title: 'Artificial Intelligence', description: 'Search algorithms, machine learning foundations, and intelligent systems.' },
  { title: 'Cybersecurity', description: 'Account protection, authentication security, and defensive web practices.' },
];

export const accounts = {
  instructor: {
    username: 'taylor.nguyen',
    email: 'taylor.nguyen@example.org',
    displayName: 'Taylor Nguyen',
  },
  learner: {
    username: 'jordan.lee',
    email: 'jordan.lee@example.org',
    displayName: 'Jordan Lee',
  },
};

export const courses = [
  {
    title: 'SQL for Everyday Analysis',
    subtitle: 'Ask useful questions of real tables',
    description: 'A hands-on introduction to reading relational data, filtering results, joining tables, and checking whether a query answers the original question. The examples use a small online-shop dataset and require no prior SQL experience.',
    level: 'BEGINNER',
    requirements: 'Basic spreadsheet experience is helpful but not required.',
    category: 'Data & Analytics',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-sql/640/360.jpg',
    sections: [
      {
        title: 'Think in tables',
        description: 'Identify rows, columns, keys, and the question to answer.',
        lessons: [
          {
            title: 'Harvard CS50 SQL: Lecture 0 — Querying (Video)',
            description: 'Direct YouTube lecture from Harvard CS50 SQL covering tables, SELECT, WHERE, LIMIT, and aggregates.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=vHYeChEf2lA',
            durationSeconds: 3600,
          },
          {
            title: 'Harvard CS50 SQL: Week 0 Lecture Notes (Document)',
            description: 'Direct official CS50 SQL Lecture 0 written notes covering SELECT, WHERE, NULL, LIKE, and ORDER BY.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://cs50.harvard.edu/sql/notes/0/',
          },
          {
            title: 'PostgreSQL Official Tutorial (Document)',
            description: 'Official PostgreSQL documentation covering tables, queries, joins, and aggregates.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://www.postgresql.org/docs/current/tutorial.html',
          },
          {
            title: 'From a question to a table',
            description: 'Recognize the entities and fields behind a reporting question.',
            content: `A useful data question is specific: “How many orders did each customer place last month?” Before writing SQL, identify the grain of the result. Here, one row should represent one customer. The orders table has one row per order and typically contains an order ID, customer ID, and order date. The customers table has one row per customer and a customer ID that links the two tables.\n\nWrite down the fields you need before selecting them. To count orders per customer, you need the customer ID from orders and a date filter. To show a customer name, you also need customers. Always ask whether missing or cancelled orders should count. A correct query answers the business question, not just a syntactically valid query.\n\nTry it: sketch two small tables with three customers and four orders. Which customer should appear if they placed no order? Your answer determines whether a normal JOIN or a LEFT JOIN is appropriate.`,
          },
          {
            title: 'Select and filter with intent',
            description: 'Use SELECT, WHERE, and ORDER BY to make a readable result.',
            content: `SELECT chooses the columns of the result, FROM names the source table, and WHERE removes rows that do not match a condition. For example: SELECT order_id, customer_id, order_date FROM orders WHERE order_date >= DATE '2026-01-01' ORDER BY order_date DESC;\n\nA date range usually needs both a beginning and an end. For January, use order_date >= DATE '2026-01-01' AND order_date < DATE '2026-02-01'. The exclusive upper bound works even when order_date stores a time of day. Avoid SELECT * in a report: an explicit column list makes the result easier to review and protects it from unrelated schema changes.\n\nTry it: adapt the query to show only completed orders for one month. Sort the newest order first. Explain which rows are excluded and why.`,
          },
        ],
      },
      {
        title: 'Answer questions across tables',
        description: 'Use joins and aggregates without counting the wrong rows.',
        lessons: [
          {
            title: 'Harvard CS50 SQL: Lecture 1 — Relating (Video)',
            description: 'Direct YouTube lecture from Harvard CS50 SQL covering ERDs, primary/foreign keys, subqueries, and JOINs.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=_2t18Hy9Z0Y',
            durationSeconds: 3600,
          },
          {
            title: 'Harvard CS50 SQL: Week 1 Lecture Notes (Document)',
            description: 'Direct official CS50 SQL Lecture 1 written notes on entity relationships, keys, and table joins.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://cs50.harvard.edu/sql/notes/1/',
          },
          {
            title: 'Join customers and orders',
            description: 'Connect related rows using a key.',
            content: `A JOIN combines rows using a relationship. SELECT c.name, o.order_id FROM customers c JOIN orders o ON o.customer_id = c.id returns only customers with matching orders. The ON clause expresses the relationship; without it, every customer could be paired with every order.\n\nUse LEFT JOIN when customers with zero orders must remain visible: SELECT c.name, o.order_id FROM customers c LEFT JOIN orders o ON o.customer_id = c.id. In this result, o.order_id is NULL for a customer without orders. Be careful where you place filters on the right table: a WHERE condition such as o.status = 'COMPLETED' removes NULL rows and can undo the “keep every customer” behavior.\n\nTry it: compare the row counts from JOIN and LEFT JOIN on your sketch from lesson one. Name one report where excluding customers with no orders would be misleading.`,
          },
          {
            title: 'Count, group, and verify',
            description: 'Calculate a result and check it against sample rows.',
            content: `GROUP BY makes one result row for each group. SELECT customer_id, COUNT(*) AS order_count FROM orders GROUP BY customer_id counts rows in orders per customer. If you join customers with LEFT JOIN, use COUNT(o.order_id), not COUNT(*), to return zero for customers with no order. COUNT(*) counts the remaining joined row even when order columns are NULL.\n\nBefore trusting an aggregate, verify it on a tiny hand-counted sample. Check whether duplicate joins can multiply rows. For a monthly trend, group by a clearly defined month and use the same date boundary in every query. Include the time zone in a report if timestamps are involved.\n\nTry it: write a query outline that lists every customer with a count of January orders. Explain why a customer with no January orders should get 0 rather than disappear.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'Check your SQL reasoning', mode: 'PRACTICE', description: 'Short self-check on filters, joins, and counts.',
        questions: [
          { content: 'Which join keeps customers who have not placed an order?', options: ['INNER JOIN', 'LEFT JOIN', 'CROSS JOIN'], answer: 'LEFT JOIN', explanation: 'LEFT JOIN retains each row from the left-hand customers table.', points: 5 },
          { content: 'In a LEFT JOIN, which expression returns zero for a customer with no orders?', options: ['COUNT(*)', 'COUNT(o.order_id)', 'SUM(1)'], answer: 'COUNT(o.order_id)', explanation: 'COUNT(column) ignores NULL values from the missing right-hand row.', points: 5 },
        ],
      },
      {
        title: 'SQL analysis checkpoint', mode: 'GRADED', description: 'Apply a date filter and explain a reporting choice.', maxAttempts: 1, timeLimitMinutes: 20,
        questions: [
          { content: 'Which date predicate includes January 2026 and excludes February 2026?', options: ["date >= '2026-01-01' AND date < '2026-02-01'", "date > '2026-01-01' AND date < '2026-01-31'", "date = '2026-01'"], answer: "date >= '2026-01-01' AND date < '2026-02-01'", explanation: 'The inclusive start and exclusive next-month boundary also handle timestamps.', points: 5 },
          { content: 'A report must list every customer, including people with zero orders. Describe the join and count expression you would use, and explain why.', type: 'ESSAY', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'Reliable APIs with HTTP',
    subtitle: 'Design requests clients can understand and retry',
    description: 'Learn the request and response ideas behind a practical JSON API: resources, status codes, validation, idempotency, and a small operational checklist. Each lesson connects an API choice to a user-visible outcome.',
    level: 'INTERMEDIATE',
    requirements: 'You should be comfortable making a request from a browser or API client.',
    category: 'Web Development',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-http/640/360.jpg',
    sections: [
      {
        title: 'Requests with clear meaning',
        description: 'Represent resources and outcomes consistently.',
        lessons: [
          {
            title: 'HTTP & REST API Networking Lecture (Video)',
            description: 'Direct YouTube lecture covering HTTP protocol fundamentals, methods, headers, and status codes.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=iYM2zFP3Zn0',
            durationSeconds: 2400,
          },
          {
            title: 'MDN Web Docs: HTTP Overview (Document)',
            description: 'Authoritative Mozilla Developer Network reference on HTTP methods, headers, and status codes.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://developer.mozilla.org/en-US/docs/Web/HTTP',
          },
          {
            title: 'Microsoft Web-Dev Open Curriculum (Slides & Lessons)',
            description: 'Open-source MIT-licensed web engineering curriculum and visual guides by Microsoft.',
            contentType: 'SLIDES',
            contentUrl: 'https://github.com/microsoft/Web-Dev-For-Beginners',
          },
          {
            title: 'Resources, methods, and responses',
            description: 'Choose an HTTP method and a response that match the action.',
            content: `An API path should name a resource, such as /courses/123, rather than a screen. GET reads it. POST creates or starts an action, PATCH changes part of it, and DELETE removes it when removal is actually supported by the product. A client should not have to guess whether a successful POST created a resource: 201 Created and a Location header make that explicit.\n\nStatus codes communicate the class of outcome. Use 400 for malformed input, 401 when authentication is missing or invalid, 403 when the caller is known but lacks permission, 404 for a missing resource, and 409 when the request conflicts with current state. The response body can add a stable machine-readable code so a frontend can show a useful message without parsing prose.\n\nTry it: design the response for creating a course draft and for trying to publish it without a lesson.`,
          },
          {
            title: 'Validate at the boundary',
            description: 'Check shape early and protect business rules in the service.',
            content: `A request may have the right JSON syntax but still be invalid. A missing title, a negative duration, and an unsupported URL are input problems. Validate simple shape at the HTTP boundary and return a field-specific error. Business rules require current data: only the course owner can edit its content, and a published course cannot lose the lesson structure on which learner progress depends. Those checks belong in the service that owns the transaction.\n\nDo not assume a disabled button is authorization. Another client can call the endpoint directly. The server must check the caller on every protected action. Keep a database constraint for facts that must remain true even under simultaneous requests, such as a unique slug.\n\nTry it: list the checks for PATCH /courses/{id} and decide which need the database.`,
          },
        ],
      },
      {
        title: 'Behave well under retries',
        description: 'Handle duplicate requests and conflicting edits.',
        lessons: [
          {
            title: 'Idempotency and lost replies',
            description: 'Prevent duplicate work when the client retries.',
            content: `Networks can lose the response even after the server has committed a request. The client sees a timeout and retries. For a payment, enrolment, or offline progress operation, applying the same change twice can be wrong. An operation ID lets the server remember the first result and answer the retry without repeating the effect. Scope the ID to the account and compare the payload: reusing the same ID for a different action should be rejected.\n\nA receipt and its business effect must commit together. If progress changes but the receipt is lost, a later retry looks new. If only the receipt commits, the operation is falsely marked complete. A database transaction keeps the pair together.\n\nTry it: draw the sequence when the server commits an operation but the network drops its response.`,
          },
          {
            title: 'Concurrency and observability',
            description: 'Protect edits and collect enough evidence to diagnose failures.',
            content: `Two editors can load the same course version and submit different changes. Without a version check, the last writer silently overwrites the first. An expectedVersion field lets the server return 409 for a stale edit; the client can reload and ask the user to reconcile. Row locks and unique constraints address other races, such as allocating the next lesson position or choosing a slug. No single mechanism solves every concurrent update.\n\nFor diagnostics, record the route, status, stable error code, request or correlation ID, and timing. Never log passwords, access tokens, reset tokens, or private lesson content. Measure the same scenario repeatedly before claiming a performance improvement.\n\nTry it: distinguish a conflict a user can resolve by refreshing from a validation error they must correct in the form.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'HTTP and reliability review', mode: 'PRACTICE', description: 'Practice selecting status codes and retry behavior.',
        questions: [
          { content: 'A signed-in user edits a course they do not own. Which response best describes the result?', options: ['401 Unauthorized', '403 Forbidden', '500 Internal Server Error'], answer: '403 Forbidden', explanation: 'The server knows the caller, but the caller lacks permission.', points: 5 },
          { content: 'The client retries an offline operation after losing the response. What should identify the original operation?', options: ['A new operation ID for each retry', 'The same operation ID and payload', 'Only the current clock time'], answer: 'The same operation ID and payload', explanation: 'A stable, account-scoped operation ID lets the server return the stored outcome.', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'Accessible Interfaces from the Start',
    subtitle: 'Make everyday journeys work for more people',
    description: 'A practical introduction to semantic structure, keyboard interaction, readable content, and testing. Work through a course catalogue and form as examples rather than treating accessibility as a last-minute checklist.',
    level: 'BEGINNER',
    requirements: 'No accessibility background is required. A browser and keyboard are enough.',
    category: 'Inclusive Design',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-a11y/640/360.jpg',
    sections: [
      {
        title: 'A page people can understand',
        description: 'Give content a meaningful order and name.',
        lessons: [
          {
            title: 'Google Chrome Developers: A11ycasts — Web Accessibility (Video)',
            description: 'Direct YouTube lecture by Google Chrome Developers introducing screen readers, focus, and semantics.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=cAZwGz_ZuwQ',
            durationSeconds: 900,
          },
          {
            title: 'Headings, landmarks, and labels',
            description: 'Use HTML structure that helps readers and assistive technology.',
            content: `A page needs a clear title and a heading order that explains its sections. A main landmark marks the primary content; navigation landmarks help users skip repeated controls. A visible form label should say what the field asks for. Placeholder text alone disappears as the user types and is not a reliable label.\n\nSemantic HTML already communicates many roles. Use a button for an action and a link for navigation. A clickable div often needs extra keyboard, focus, and screen-reader work to behave like a real control. Keep error messages next to the field they describe and connect them programmatically when possible.\n\nTry it: open a course registration form and list its headings, landmarks, button names, and input labels in reading order.`,
          },
          {
            title: 'Write instructions that stay useful',
            description: 'Make content understandable without relying on color alone.',
            content: `A red border may signal an error to some users, but it does not explain what to fix. Pair color with text such as “Email must contain an @ sign.” Use ordinary words and give the next step. Link labels should make sense out of context; “View course outline” is clearer than “Click here.”\n\nImages need alternate text when they convey information. Decorative images should not be announced as content. A chart should include the key result in text, and a video used for instruction should have captions or an equivalent text explanation. Test at a narrow width and at 200% zoom, where long words or wide tables may overflow.\n\nTry it: rewrite one vague error and one vague link label from a page you use often.`,
          },
        ],
      },
      {
        title: 'Interactions everyone can reach',
        description: 'Use the keyboard and test the complete journey.',
        lessons: [
          {
            title: 'Keyboard and focus',
            description: 'Make every essential action reachable and predictable.',
            content: `Put the mouse aside and navigate with Tab, Shift+Tab, Enter, Space, and Escape. The focus indicator should remain visible. A menu should open from its trigger, close with Escape, and return focus to a sensible place. After a dialog opens, focus should move inside it; after it closes, focus should return to the control that opened it.\n\nA keyboard test follows a task, not only a page. For a course platform, try searching the catalogue, opening a course, enrolling, starting a lesson, and returning to the outline. If a control cannot be reached or its purpose is unclear, the journey is broken even if an automated checker finds no error.\n\nTry it: complete one learning task without a mouse and write down the first confusing focus transition.`,
          },
          {
            title: 'Measure and improve accessibility',
            description: 'Combine automated checks with human task testing.',
            content: `Automated tools can detect missing labels, some contrast failures, and invalid structure. They cannot tell whether the words in a label are helpful, whether focus moves to the right place, or whether a lesson is understandable. Combine a tool report with keyboard-only use, screen-reader checks, mobile width, and zoom. Record the browser, viewport, task, observed failure, and fix.\n\nPrioritize blockers on the main path. A login form without usable labels prevents access to every course; a minor decorative contrast issue has less immediate impact. After a fix, rerun the same task and keep the before-and-after evidence. Accessibility is an ongoing quality property of the product, not a single score.\n\nTry it: choose one course journey, define a success criterion, and list the evidence needed to show it works for keyboard users.`,
          },
          {
            title: 'W3C Accessibility Presentations (Slides)',
            description: 'Official W3C WAI slide decks covering inclusive web design.',
            contentType: 'SLIDES',
            contentUrl: 'https://www.w3.org/WAI/presentations/',
          },
          {
            title: 'WCAG Quick Reference Guide (Document)',
            description: 'Official W3C WCAG reference checklist for semantic and keyboard criteria.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://www.w3.org/TR/WCAG22/',
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'Inclusive interface review', mode: 'PRACTICE', description: 'Check key design choices for accessible journeys.',
        questions: [
          { content: 'Which element is the best default for an action that submits a form?', options: ['A button', 'A link', 'A clickable div'], answer: 'A button', explanation: 'A button has the expected keyboard and accessibility semantics for an action.', points: 5 },
          { content: 'Which test complements an automated accessibility scan?', options: ['Only checking a screenshot', 'Completing a task with a keyboard', 'Removing visible focus outlines'], answer: 'Completing a task with a keyboard', explanation: 'Task testing catches focus and interaction problems an automated scan cannot judge.', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'Python for Data Processing',
    subtitle: 'Clean, transform, and summarize structured datasets reliably',
    description: 'Build a repeatable Python workflow for loading CSV files, handling missing values, computing summary statistics, and exporting clean tables. Each lesson focuses on small, verifiable datasets and clear data-quality checks.',
    level: 'BEGINNER',
    requirements: 'Basic familiarity with variables, loops, and functions in any programming language.',
    category: 'Data & Analytics',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-python-data/640/360.jpg',
    sections: [
      {
        title: 'Inspecting and cleaning raw tables',
        description: 'Detect malformed rows, missing fields, and inconsistent types early.',
        lessons: [
          {
            title: 'Harvard CS50P: Lecture 0 — Functions & Variables (Video)',
            description: 'Direct YouTube lecture from Harvard CS50 Python introducing functions, variables, and data types.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=JP7ITIXGpHk',
            durationSeconds: 3600,
          },
          {
            title: 'Course overview clip (HTML5 Sample Video)',
            description: 'Short 10-second Creative Commons video clip to verify native HTML5 video playback and 90% auto-completion.',
            contentType: 'VIDEO',
            contentUrl: 'https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4',
            durationSeconds: 10,
          },
          {
            title: 'Harvard CS50P: Python Lecture 0 Notes (Document)',
            description: 'Official Harvard CS50 Introduction to Programming with Python lecture notes on functions and data types.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://cs50.harvard.edu/python/notes/0/',
          },
          {
            title: 'Microsoft Data Science Open Curriculum (Slides & Labs)',
            description: 'MIT-licensed 20-lesson Data Science curriculum with notebooks and visual guides by Microsoft.',
            contentType: 'SLIDES',
            contentUrl: 'https://github.com/microsoft/Data-Science-For-Beginners',
          },
          {
            title: '10 minutes to pandas (Official Document)',
            description: 'Official pandas quick-start documentation for DataFrame operations.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://pandas.pydata.org/docs/user_guide/10min.html',
          },
          {
            title: 'Reading CSV data safely',
            description: 'Parse delimited files with explicit encodings and schema checks.',
            content: `Real-world CSV files often arrive with unexpected encodings, extra whitespace, or inconsistent column names. Always specify UTF-8 encoding explicitly when opening a file and inspect the header row before processing any records. Treating every incoming field as a string until validated prevents silent parsing failures.\n\nBefore writing transformation logic, log the total row count, column names, and a small preview of the first five records. When a numeric column contains symbols such as currency signs or stray commas, clean them with a dedicated helper function and record how many rows failed conversion.\n\nTry it: write a short checklist of five validation rules you would run on an exported student-enrolment CSV before computing course completion averages.`,
          },
          {
            title: 'Handling missing and duplicate values',
            description: 'Choose whether to drop, impute, or flag incomplete rows.',
            content: `Missing values rarely mean the same thing across every column. An empty completion date usually indicates an in-progress learner rather than a corrupted row, whereas a missing user identifier breaks relational joins. Decide the rule per column and document why.\n\nDuplicate records distort totals and averages. Define a natural key—such as (user_id, course_id)—and verify uniqueness before aggregating. Whenever you drop or fill rows, print a short summary comparing input row counts with output row counts so downstream reviewers can audit every data-cleaning decision.\n\nTry it: explain why replacing missing exam scores with the class mean could distort pass-rate reporting compared with keeping them as unsubmitted.`,
          },
        ],
      },
      {
        title: 'Aggregating and verifying outputs',
        description: 'Group records accurately and validate summary metrics.',
        lessons: [
          {
            title: 'Harvard CS50P: Week 1 Slides & Materials (Slides)',
            description: 'Official CS50 Python Week 1 slides, code examples, and exercises on conditionals and logic.',
            contentType: 'SLIDES',
            contentUrl: 'https://cs50.harvard.edu/python/2022/weeks/1/',
          },
          {
            title: 'Harvard CS50P: Lecture 1 Notes (Document)',
            description: 'Direct official CS50P written lecture notes on conditionals, comparisons, and control flow.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://cs50.harvard.edu/python/notes/1/',
          },
          {
            title: 'Grouping and summarizing metrics',
            description: 'Compute counts, averages, and percentiles per category.',
            content: `Once a dataset is clean, grouping turns raw events into actionable metrics. Common patterns include enrolments per category, median session duration, and completion rate per cohort. Always check whether the denominator should include all registered learners or only active participants.\n\nAverages alone can hide skewed distributions. Pairing a median (p50) with a 95th percentile (p95) reveals whether a few slow outliers are pulling the mean upward. Keep intermediate aggregation steps small and testable so each metric can be traced back to its source rows.\n\nTry it: compare mean and median response time on five requests [12, 14, 15, 18, 420] ms and explain what each statistic reveals.`,
          },
          {
            title: 'Writing repeatable data scripts',
            description: 'Separate configuration, transformation, and output checks.',
            content: `A reliable data script never hard-codes machine-specific file paths or overwrites raw input files in place. Read input and output locations from command-line arguments or environment variables, and write cleaned results to a new file.\n\nAdd lightweight assertions at the end of the pipeline: verify that no required column is null, percentages stay within 0 to 100, and total counts reconcile with expectations. These fast checks catch regressions immediately whenever the upstream data format changes.\n\nTry it: list three post-processing assertions you would add to a script that generates monthly course completion reports.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'Python data cleaning check', mode: 'PRACTICE', description: 'Review safe parsing, missing values, and percentile metrics.',
        questions: [
          { content: 'Why should a data script pair p50 (median) with p95 instead of reporting only the mean?', options: ['The mean hides extreme outliers in skewed distributions', 'Percentiles require no sorting', 'The mean cannot be computed on integers'], answer: 'The mean hides extreme outliers in skewed distributions', explanation: 'Outliers pull the arithmetic mean sharply upward, whereas p50 and p95 show typical and tail behavior.', points: 5 },
          { content: 'What is the safest practice regarding raw input CSV files in a pipeline?', options: ['Overwrite the input file in place', 'Keep raw files immutable and write cleaned output to a new path', 'Delete the raw file before validation'], answer: 'Keep raw files immutable and write cleaned output to a new path', explanation: 'Preserving raw inputs allows auditing and safe re-runs when rules change.', points: 5 },
        ],
      },
      {
        title: 'Data quality checkpoint', mode: 'GRADED', description: 'Evaluate a deduplication choice and explain a data-cleaning policy.', maxAttempts: 1, timeLimitMinutes: 20,
        questions: [
          { content: 'Which key best detects duplicate course enrolments for the same learner?', options: ['(user_id, course_id)', '(created_at)', '(course_title)'], answer: '(user_id, course_id)', explanation: 'Enrolment uniqueness is defined by the pair of learner and course identifiers.', points: 5 },
          { content: 'Describe how you would handle missing completion dates versus missing user IDs in an enrolment table, and justify the difference.', type: 'ESSAY', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'Modern Software Engineering & Git Workflows',
    subtitle: 'Collaborate cleanly with modular boundaries, reviews, and CI',
    description: 'Master practical engineering habits used by production teams: branching and pull requests, modular architecture, automated regression testing, and structured defect triage. Designed for multi-developer web projects.',
    level: 'INTERMEDIATE',
    requirements: 'Experience writing code in at least one team project and basic Git commands.',
    category: 'Software Engineering',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-swe-git/640/360.jpg',
    sections: [
      {
        title: 'Version control and code review',
        description: 'Keep branches focused, reviewable, and safe to merge.',
        lessons: [
          {
            title: 'Harvard CS50W: Lecture 1 — Git & Version Control (Video)',
            description: 'Direct YouTube lecture from Harvard CS50W covering Git commits, branching, merging, and pull requests.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=NcoBAfJ6l2Q',
            durationSeconds: 3000,
          },
          {
            title: 'Pro Git Official Book (Document)',
            description: 'Complete open-source Pro Git reference covering branching, rebasing, and collaborative workflows.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://git-scm.com/book/en/v2',
          },
          {
            title: 'Feature branches and atomic commits',
            description: 'Structure commits so changes are easy to inspect and revert.',
            content: `A shared main branch stays healthy when every feature or bug fix develops on a short-lived branch. Keep each pull request focused on a single cohesive goal rather than mixing refactoring, schema changes, and unrelated UI tweaks in one large diff.\n\nWrite commit messages that explain both what changed and why. Prefixing commits with a clear scope—such as feat(auth), fix(offline), or docs(qa)—makes release notes and bisecting regressions significantly faster. Rebase or merge from main regularly to resolve small conflicts early instead of facing massive merge conflicts before a deadline.\n\nTry it: take a recent multi-file change and split it mentally into two clean, independently testable commits.`,
          },
          {
            title: 'Effective pull request reviews',
            description: 'Check correctness, edge cases, and security boundaries first.',
            content: `Automated linters and formatters should handle style rules so human reviewers can focus on design, edge cases, and security. Start a review by reading the PR description and verifying how the author tested the change.\n\nLook specifically for missing authorization checks, unhandled error states, race conditions, and unverified assumptions about external input. Give concrete, respectful feedback that distinguishes blocking defects from optional suggestions. A strong review culture spreads system knowledge across the entire team rather than concentrating it in one person.\n\nTry it: write a three-item review checklist tailored to backend REST endpoints.`,
          },
        ],
      },
      {
        title: 'Modular design and automated testing',
        description: 'Prevent architectural drift with clear seams and multi-layer tests.',
        lessons: [
          {
            title: 'Modular monolith boundaries',
            description: 'Decouple domains using explicit APIs and domain events.',
            content: `Many teams reach for distributed microservices too early and pay heavy operational overhead. A modular monolith delivers clean domain separation inside a single deployable unit by restricting cross-module access to narrow public interfaces and asynchronous domain events.\n\nEnforcing module boundaries automatically in tests prevents accidental shortcuts—such as one module directly querying another module's private repository. When boundaries stay explicit, teams can evolve schemas, write targeted slice tests, and onboard new contributors without unintended side effects.\n\nTry it: identify two modules in an online learning platform that should communicate through domain events rather than direct table joins.`,
          },
          {
            title: 'Building a balanced test pyramid',
            description: 'Combine fast unit tests, database integration, and E2E flows.',
            content: `No single test layer catches every class of bug. Fast unit tests verify pure business calculations in milliseconds; database integration tests validate SQL queries, migrations, and transactions against a real engine; and browser end-to-end tests confirm that authentication, routing, and UI state work together.\n\nAvoid testing only happy paths. Negative tests—such as unauthorized role access, expired tokens, and duplicate network retries—protect the most critical system invariants. Run core suites automatically in Continuous Integration on every push so regressions are caught before code reaches main.\n\nTry it: classify four test cases (password hashing, Flyway migration, RBAC 403 check, and login UI) into the right layer of the test pyramid.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'Engineering workflow review', mode: 'PRACTICE', description: 'Self-check on branching, modularity, and testing layers.',
        questions: [
          { content: 'Why should linters enforce code formatting automatically in CI?', options: ['So human reviewers can focus on logic, edge cases, and security', 'To replace all unit tests', 'To avoid writing commit messages'], answer: 'So human reviewers can focus on logic, edge cases, and security', explanation: 'Automating style checks eliminates trivial review noise and improves defect detection.', points: 5 },
          { content: 'Which test layer is best suited for verifying Flyway migrations and unique constraints?', options: ['Pure unit tests with mocks', 'Database integration tests against PostgreSQL', 'Static CSS linting'], answer: 'Database integration tests against PostgreSQL', explanation: 'Real database integration tests validate actual SQL syntax, constraints, and transactional behavior.', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'Docker & Containerized Deployments',
    subtitle: 'Package, configure, and run multi-service web stacks reproducibly',
    description: 'Learn how to build minimal multi-stage Docker images, isolate internal databases with Docker Compose networks, externalize secrets safely, and verify container health before serving traffic.',
    level: 'INTERMEDIATE',
    requirements: 'Basic Linux command-line usage and familiarity with a web backend and relational database.',
    category: 'Cloud & DevOps',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-docker/640/360.jpg',
    sections: [
      {
        title: 'Building secure container images',
        description: 'Use multi-stage builds and least-privilege runtime users.',
        lessons: [
          {
            title: 'Docker Tutorial for Beginners — Full Lecture (Video)',
            description: 'Direct YouTube lecture by freeCodeCamp covering Docker images, containers, networks, and Compose.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=fqMOX6JJhGo',
            durationSeconds: 3600,
          },
          {
            title: 'Docker Official Get Started Guide (Document)',
            description: 'Official Docker documentation covering containers, multi-stage Dockerfiles, and Compose.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://docs.docker.com/get-started/',
          },
          {
            title: 'Multi-stage Dockerfiles',
            description: 'Separate build toolchains from minimal runtime images.',
            content: `Shipping a full SDK, build cache, and source tree inside a production container wastes bandwidth and expands the attack surface. A multi-stage Dockerfile compiles the application in a build stage (such as a JDK image) and copies only the final executable artifact into a lean runtime image (such as a JRE image).\n\nOrder Dockerfile instructions from least frequently changed to most frequently changed. Copying dependency descriptors before application source code allows Docker to cache downloaded libraries across builds, cutting rebuild times dramatically during active development.\n\nTry it: explain why copying pom.xml and downloading dependencies before COPY src src speeds up repeated container builds.`,
          },
          {
            title: 'Non-root execution and secret hygiene',
            description: 'Protect runtime containers and keep credentials out of images.',
            content: `Running a containerized service as root gives an attacker unnecessary privileges if a runtime vulnerability is exploited. Create a dedicated system user with no login shell and switch to it with the USER instruction before defining ENTRYPOINT.\n\nNever bake database passwords, JWT signing keys, or API tokens into a Dockerfile or commit a populated .env file to Git. Inject secrets strictly at runtime through environment files or a secret manager, and keep a sanitized .env.example template in version control so teammates know every required variable.\n\nTry it: list three credentials that must always be externalized via environment variables in a Spring Boot and PostgreSQL deployment.`,
          },
        ],
      },
      {
        title: 'Multi-container orchestration with Compose',
        description: 'Coordinate health checks, private networks, and persistent volumes.',
        lessons: [
          {
            title: 'Health checks and startup ordering',
            description: 'Wait for database readiness before starting application containers.',
            content: `A container starting does not mean the service inside it is ready to accept connections. PostgreSQL may need several seconds to initialize storage before responding to JDBC requests. Defining a health check such as pg_isready allows Docker Compose to track actual readiness.\n\nPairing depends_on with condition: service_healthy ensures the backend starts and runs schema migrations only after the database passes its health check. This removes flaky startup crashes and makes single-command stack launches reliable across laptops and cloud servers.\n\nTry it: trace what happens when a Spring Boot container starts two seconds before PostgreSQL finishes initializing without a health check.`,
          },
          {
            title: 'Network isolation and persistent volumes',
            description: 'Keep databases private and preserve state across container restarts.',
            content: `In a production Compose stack, only public entry points—such as the web frontend or API gateway—should publish host ports. Leaving PostgreSQL port 5432 unpublished restricts database traffic strictly to sibling containers inside the isolated bridge network.\n\nContainer filesystems are ephemeral: recreating a container discards anything written outside a mounted volume. Mounting a named Docker volume to /var/lib/postgresql/data ensures user accounts, courses, and audit logs survive image upgrades and server restarts.\n\nTry it: explain the difference between removing containers with docker compose down versus docker compose down -v.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'Container fundamentals check', mode: 'PRACTICE', description: 'Verify image security, health checks, and volume behavior.',
        questions: [
          { content: 'Why should PostgreSQL port 5432 remain unpublished in a single-host production Compose file?', options: ['So only containers inside the private Docker network can reach the database', 'Because PostgreSQL cannot use TCP ports', 'To disable Docker volumes'], answer: 'So only containers inside the private Docker network can reach the database', explanation: 'Unpublishing the host port reduces external attack surface while preserving internal container-to-container JDBC access.', points: 5 },
          { content: 'What is the primary benefit of a two-stage Dockerfile for Java applications?', options: ['Smaller runtime image without build tools or source code', 'Automatic SQL schema generation', 'Bypassing environment variables'], answer: 'Smaller runtime image without build tools or source code', explanation: 'The final JRE image omits the JDK and Maven cache, reducing size and attack surface.', points: 5 },
        ],
      },
      {
        title: 'Deployment readiness checkpoint', mode: 'GRADED', description: 'Assess production configuration and persistence rules.', maxAttempts: 1, timeLimitMinutes: 20,
        questions: [
          { content: 'Which Docker Compose directive ensures the backend waits until PostgreSQL accepts connections?', options: ['depends_on with condition: service_healthy', 'restart: always alone', 'expose: 5432'], answer: 'depends_on with condition: service_healthy', explanation: 'Startup order alone waits only for container launch, not database readiness.', points: 5 },
          { content: 'Explain two security risks of committing a populated .env file to Git and describe how a team should manage environment configuration safely.', type: 'ESSAY', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'Data Structures & Algorithmic Thinking',
    subtitle: 'Choose the right structures and analyze time-space trade-offs',
    description: 'Strengthen problem-solving intuition for software engineering interviews and real backend performance. Explore hash tables, trees, graphs, and complexity analysis using practical platform examples.',
    level: 'ADVANCED',
    requirements: 'Comfort with recursion, basic programming syntax, and reading pseudocode.',
    category: 'Computer Science',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-algorithms/640/360.jpg',
    sections: [
      {
        title: 'Hash tables, trees, and indexing',
        description: 'Understand how storage structures power fast queries.',
        lessons: [
          {
            title: 'MIT 6.006: Lecture 1 — Algorithms and Computation (Video)',
            description: 'Direct YouTube lecture from MIT OpenCourseWare 6.006 introducing asymptotic analysis and problem modeling.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=ZA-tUyM_y7s',
            durationSeconds: 3000,
          },
          {
            title: 'MIT 6.006 Official Course Slides & Problem Sets (Slides)',
            description: 'Official MIT OpenCourseWare 6.006 (Spring 2020) lecture slides and recitation notes.',
            contentType: 'SLIDES',
            contentUrl: 'https://ocw.mit.edu/courses/6-006-introduction-to-algorithms-spring-2020/',
          },
          {
            title: 'Hash maps and collision trade-offs',
            description: 'Achieve O(1) average lookup while guarding against worst-case growth.',
            content: `Hash tables map keys to array buckets through a hash function, delivering O(1) average time for lookup, insertion, and deletion. In web backends, hash maps power in-memory caches, rate-limiter buckets, and deduplication sets.\n\nPerformance depends on load factor and hash distribution. As buckets fill up, resizing allocates a larger array and rehashes existing keys, keeping lookup fast at the cost of occasional O(n) rehash spikes. Always define immutable, well-distributed keys and monitor memory bounds so an unbounded map cannot exhaust heap space under abusive traffic.\n\nTry it: explain why an in-memory map storing rate-limit counters per IP address needs an eviction policy or TTL.`,
          },
          {
            title: 'B-Trees behind relational indexes',
            description: 'Why databases prefer balanced multi-way trees for range queries.',
            content: `While hash indexes excel at exact equality lookups, relational databases rely primarily on B-Trees because they preserve sorted key order and minimize disk page reads. A B-Tree keeps height logarithmic even across millions of rows, supporting both point lookups and range scans such as created_at >= '2026-01-01'.\n\nComposite indexes follow the leftmost-prefix rule: an index on (user_id, operation_id) accelerates queries filtering by user_id alone or by both columns, but not by operation_id alone. Adding indexes speeds up reads while slightly slowing writes, so index design should always follow real query patterns.\n\nTry it: explain why indexing (user_id, operation_id) speeds up offline sync idempotency checks.`,
          },
        ],
      },
      {
        title: 'Graphs and dependency ordering',
        description: 'Model prerequisites and detect cycles cleanly.',
        lessons: [
          {
            title: 'Representing graphs and traversals',
            description: 'Use adjacency lists with BFS and DFS for connected data.',
            content: `Graphs model relationships such as course prerequisites, module dependencies, and social networks. For sparse graphs—where most pairs of nodes are not directly connected—an adjacency list uses O(V + E) memory and iterates over neighbors efficiently.\n\nBreadth-First Search (BFS) explores level by level using a queue, making it ideal for shortest unweighted paths. Depth-First Search (DFS) explores deeply using recursion or a stack and underpins cycle detection and connected-component analysis.\n\nTry it: represent a four-course prerequisite chain as an adjacency list and trace BFS starting from the introductory course.`,
          },
          {
            title: 'Topological sort and cycle detection',
            description: 'Order prerequisite tasks and reject circular dependencies.',
            content: `When tasks or courses have prerequisites, a valid execution order exists if and only if the directed graph is acyclic (a DAG). Topological sorting produces a linear sequence where every prerequisite appears before its dependent item.\n\nKahn's algorithm tracks each node's in-degree and repeatedly removes nodes with in-degree zero. If fewer than V nodes are processed, the remaining nodes contain a cycle—a technique widely used in build tools, database migration planners, and module-dependency verifiers.\n\nTry it: describe how Kahn's algorithm detects a circular dependency between two backend modules.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'Algorithms and indexing review', mode: 'PRACTICE', description: 'Check complexity, B-Tree behavior, and topological sorting.',
        questions: [
          { content: 'Why do relational databases favor B-Tree indexes over hash indexes for date ranges?', options: ['B-Trees maintain sorted order for efficient range scans', 'B-Trees never use memory', 'Hash indexes cannot store integers'], answer: 'B-Trees maintain sorted order for efficient range scans', explanation: 'Sorted keys in B-Tree leaf pages allow sequential range traversal.', points: 5 },
          { content: 'In Kahn’s algorithm, what does it mean if the output contains fewer vertices than the total graph?', options: ['The graph contains at least one cycle', 'The graph is completely disconnected', 'All edges have weight zero'], answer: 'The graph contains at least one cycle', explanation: 'Nodes inside a cycle never reach in-degree zero and remain unprocessed.', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'Progressive Web Apps & Offline-First Design',
    subtitle: 'Build resilient web experiences that survive unstable networks',
    description: 'Explore Service Workers, web app manifests, IndexedDB storage isolation, and deterministic reconnect synchronization. Learn how modern web apps deliver dependable study experiences on intermittent mobile connections.',
    level: 'ADVANCED',
    requirements: 'Solid understanding of JavaScript promises, HTTP caching, and browser developer tools.',
    category: 'Web Development',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-pwa/640/360.jpg',
    sections: [
      {
        title: 'Installable shells and caching strategies',
        description: 'Serve reliable interfaces with Service Workers and manifests.',
        lessons: [
          {
            title: 'Multimedia playback preview (Sample Video)',
            description: 'Open-license Blender trailer clip demonstrating online video streaming alongside offline text lessons.',
            contentType: 'VIDEO',
            contentUrl: 'https://download.blender.org/durian/trailer/sintel_trailer-480p.mp4',
            durationSeconds: 52,
          },
          {
            title: 'MDN Progressive Web Apps Guide (Document)',
            description: 'Official Mozilla Developer Network guide covering manifests, Service Workers, and offline caching.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://developer.mozilla.org/en-US/docs/Web/Progressive_web_apps',
          },
          {
            title: 'Web App Manifest and Service Worker lifecycle',
            description: 'Register, install, activate, and update offline caches cleanly.',
            content: `A Progressive Web App combines a Web App Manifest—declaring app name, icons, theme color, and standalone display mode—with a Service Worker that intercepts network requests. Because Service Workers can intercept traffic, browsers require HTTPS in production (with localhost exempted for local development).\n\nDuring the install phase, the Service Worker pre-caches essential shell assets under a versioned cache name. During activate, it deletes obsolete cache versions so users do not remain stuck on stale JavaScript bundles. Designing explicit cache versioning prevents subtle mismatches between cached HTML and updated API contracts.\n\nTry it: inspect the Application tab in Chrome DevTools to verify manifest fields and active Service Worker state.`,
          },
          {
            title: 'Network-first versus cache-first caching',
            description: 'Match each asset type to the safest freshness strategy.',
            content: `Choosing one caching strategy for every request causes trouble. Immutable hashed JavaScript and CSS bundles work best with cache-first: once cached, they load instantly without network round trips. HTML navigation routes benefit from network-first so online users receive the latest deployment while offline users seamlessly fall back to the cached shell.\n\nDynamic authenticated API responses should generally avoid generic HTTP cache storage on shared devices. Instead, persist only approved offline payloads inside account-scoped IndexedDB stores that can be cleared immediately when a user logs out.\n\nTry it: explain why caching authenticated /api/v1/auth/me responses in a shared browser cache is a security risk.`,
          },
        ],
      },
      {
        title: 'Offline storage and conflict resolution',
        description: 'Isolate user data and reconcile mutations deterministically.',
        lessons: [
          {
            title: 'Account-scoped IndexedDB and storage quotas',
            description: 'Prevent cross-account leaks and browser quota exhaustion.',
            content: `IndexedDB provides asynchronous, structured client-side storage suited for offline text lessons and queued study events. On shared lab computers or family tablets, namespace every store or key prefix by user identifier (such as v1:user:<id>) and purge local queues on logout or account switch.\n\nBrowsers enforce storage quotas and may evict large caches under disk pressure. Caching compact text lessons and practice quizzes keeps storage footprints small and predictable, whereas downloading multi-gigabyte video streams offline often triggers quota failures on mobile devices.\n\nTry it: outline the exact steps a frontend should execute when User A logs out with two unsynced offline progress items and User B signs in.`,
          },
          {
            title: 'Deterministic conflict resolution: furthest-wins',
            description: 'Avoid data regression caused by naive client timestamps.',
            content: `Naive last-write-wins synchronization relies on client device clocks, which can drift or allow a stale offline device to overwrite newer online progress. For monotonic domains such as lesson progress, a furthest-wins merge guarantees that completion percentage never regresses when an older offline event arrives late.\n\nPair deterministic merging with idempotent operation receipts: each queued mutation carries a unique operationId and a SHA-256 payload digest. If a network drop loses the server acknowledgment, replaying the identical operation safely returns DUPLICATE instead of double-counting attempts, while reusing an ID with altered data is rejected with HTTP 409.\n\nTry it: trace the server outcome when a learner reaches 90% online, then reconnects a tablet holding a queued 40% offline update.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'PWA and offline sync review', mode: 'PRACTICE', description: 'Check Service Worker strategies, isolation, and conflict resolution.',
        questions: [
          { content: 'Which caching strategy best fits HTML navigation routes in a PWA shell?', options: ['Network-first with cached shell fallback', 'Cache-only forever', 'No caching at all'], answer: 'Network-first with cached shell fallback', explanation: 'Network-first delivers fresh releases online while falling back to the cached shell when offline.', points: 5 },
          { content: 'Under a furthest-wins policy, what happens if an offline update (40%) arrives after the server already recorded 90% progress?', options: ['The stale 40% update is safely ignored and 90% is preserved', 'Server progress regresses to 40%', 'The account is suspended'], answer: 'The stale 40% update is safely ignored and 90% is preserved', explanation: 'Furthest-wins prevents stale offline updates from overwriting further online progress.', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'HTML & CSS Foundations for Responsive Web',
    subtitle: 'Build semantic layouts that adapt cleanly from mobile to desktop',
    description: 'Learn modern HTML5 document semantics, CSS box model, flexbox, grid, and responsive breakpoints so every web page remains readable at 375px mobile width and 200% zoom without horizontal overflow.',
    level: 'BEGINNER',
    requirements: 'No prior coding experience needed; only a modern browser and text editor.',
    category: 'Web Development',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-html-css/640/360.jpg',
    sections: [
      {
        title: 'Semantic HTML and responsive CSS',
        description: 'Structure pages cleanly and build fluid layouts.',
        lessons: [
          {
            title: 'Harvard CS50W: Lecture 0 — HTML & CSS (Video)',
            description: 'Direct YouTube lecture from Harvard CS50W introducing HTML5 tags, CSS selectors, flexbox, and media queries.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=zFZrkCIc2Oc',
            durationSeconds: 3600,
          },
          {
            title: 'Harvard CS50W Week 0 Notes & Slides (Slides)',
            description: 'Official CS50W Week 0 lecture notes, code examples, and slides on HTML and CSS.',
            contentType: 'SLIDES',
            contentUrl: 'https://cs50.harvard.edu/web/2020/weeks/0/',
          },
          {
            title: 'Harvard CS50W Lecture 0 Written Notes (Document)',
            description: 'Direct official CS50W written notes covering HTML5 DOM structure, forms, CSS flexbox, and responsive breakpoints.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://cs50.harvard.edu/web/notes/0/',
          },
          {
            title: 'MDN CSS Styling Basics (Document)',
            description: 'Official Mozilla Developer Network guide to selectors, cascade, and layout fundamentals.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://developer.mozilla.org/en-US/docs/Learn_web_development/Core/Styling_basics',
          },
          {
            title: 'Preventing horizontal overflow on mobile viewports',
            description: 'Use fluid containers, flex-wrap, and constrained media widths.',
            content: `Horizontal overflow happens whenever an element's minimum width exceeds the viewport—most commonly due to fixed pixel widths, unwrapped navigation bars, or wide tables. Setting box-sizing: border-box globally and max-width: 100% on images prevents most accidental overflows immediately.\n\nFor navigation bars and toolbars, prefer flex-wrap: wrap or a responsive drawer menu on narrow screens (375px). Always wrap wide data tables inside an overflow-x-auto container so the table scrolls locally without breaking the entire page layout at 200% zoom.\n\nTry it: open DevTools at 375px width and verify that document.documentElement.scrollWidth does not exceed window.innerWidth.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'HTML & CSS layout check', mode: 'PRACTICE', description: 'Verify semantic elements and responsive overflow rules.',
        questions: [
          { content: 'Which CSS property helps a horizontal flex toolbar wrap cleanly on a 375px mobile screen?', options: ['flex-wrap: wrap', 'white-space: nowrap', 'position: fixed'], answer: 'flex-wrap: wrap', explanation: 'Allowing flex items to wrap onto new lines prevents horizontal overflow on narrow viewports.', points: 5 },
          { content: 'Which HTML5 landmark identifies the primary unique content of a page?', options: ['<main>', '<div>', '<span>'], answer: '<main>', explanation: 'The <main> landmark enables screen readers and skip links to jump directly to primary content.', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'JavaScript & Interactive DOM Programming',
    subtitle: 'Handle events, asynchronous requests, and dynamic UI state',
    description: 'Master core JavaScript programming for the browser: DOM manipulation, event listeners, Fetch API requests, promises, and predictable client-side state updates.',
    level: 'INTERMEDIATE',
    requirements: 'Basic familiarity with HTML elements and CSS selectors.',
    category: 'Web Development',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-javascript/640/360.jpg',
    sections: [
      {
        title: 'DOM events and asynchronous JavaScript',
        description: 'Connect user actions to API calls and UI updates cleanly.',
        lessons: [
          {
            title: 'Harvard CS50W: Lecture 5 — JavaScript (Video)',
            description: 'Direct YouTube lecture from Harvard CS50W covering DOM events, local storage, and Fetch API.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=x5trGVMKTdY',
            durationSeconds: 3600,
          },
          {
            title: 'Harvard CS50W Lecture 5 Notes (Document)',
            description: 'Official CS50W written lecture notes and code samples for browser JavaScript.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://cs50.harvard.edu/web/notes/5/',
          },
          {
            title: 'Handling async API calls and error states',
            description: 'Keep UI responsive with loading indicators and structured error handling.',
            content: `Browser code runs on a single main thread, so network requests must be asynchronous using async/await and Fetch. Always check response.ok after calling fetch(), because Fetch only rejects its promise on network failures and does not automatically throw on HTTP 400 or 500 responses.\n\nPair every asynchronous action with explicit loading, success, and error UI states. Disable submit buttons while a request is in flight to prevent accidental duplicate submissions, and announce form errors inside an accessible role="alert" container.\n\nTry it: write an async helper that checks response.ok, parses RFC 9457 problem details JSON, and surfaces a clear message to the user.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'JavaScript & Fetch check', mode: 'PRACTICE', description: 'Check Fetch error handling and DOM event best practices.',
        questions: [
          { content: 'Does the browser fetch() promise reject automatically on an HTTP 404 or 500 response?', options: ['No, you must inspect response.ok or response.status', 'Yes, always', 'Only in Safari'], answer: 'No, you must inspect response.ok or response.status', explanation: 'fetch() only rejects on network failures or aborted requests; HTTP error statuses resolve normally.', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'Automated Testing & CI/CD Pipelines',
    subtitle: 'Ship reliable web applications with unit, E2E, and CI gates',
    description: 'Design automated test suites combining backend integration tests, Playwright browser end-to-end tests, and GitHub Actions Continuous Integration pipelines to catch regressions before release.',
    level: 'INTERMEDIATE',
    requirements: 'Basic Git workflow knowledge and experience with a web backend or frontend.',
    category: 'Software Engineering',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-testing-ci/640/360.jpg',
    sections: [
      {
        title: 'Testing strategies and CI automation',
        description: 'Automate regression checks on every pull request.',
        lessons: [
          {
            title: 'Harvard CS50W: Lecture 7 — Testing & CI/CD (Video)',
            description: 'Direct YouTube lecture from Harvard CS50W on unit testing, browser testing, and GitHub Actions.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=WbRDkJ4lPdY',
            durationSeconds: 3600,
          },
          {
            title: 'Harvard CS50W Week 7 Testing Resources (Slides)',
            description: 'Official CS50W Week 7 slides and CI workflow examples.',
            contentType: 'SLIDES',
            contentUrl: 'https://cs50.harvard.edu/web/2020/weeks/7/',
          },
          {
            title: 'Writing deterministic end-to-end tests',
            description: 'Avoid flaky waits and isolate test data per run.',
            content: `Flaky end-to-end tests erode team trust faster than having too few tests. Never rely on arbitrary fixed sleep() calls; instead use framework assertions that auto-wait for visible elements, network responses, or URL transitions.\n\nIsolate test runs by generating unique usernames or emails per execution, cleaning up state, and testing both happy paths and negative authorization boundaries. Capture traces and screenshots automatically on failure so CI logs explain exactly what went wrong.\n\nTry it: list three assertions that prove a logout button truly invalidated a user session.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'Testing & CI checkpoint', mode: 'GRADED', description: 'Verify test isolation and CI design principles.', maxAttempts: 1, timeLimitMinutes: 20,
        questions: [
          { content: 'Why should browser E2E tests avoid hardcoded sleep(5000) calls?', options: ['They make suites slow and flaky across different machine speeds', 'Browsers disallow timers', 'They break CSS'], answer: 'They make suites slow and flaky across different machine speeds', explanation: 'Auto-retrying assertions wait only as long as needed and adapt cleanly to CI latency.', points: 5 },
          { content: 'Explain why negative authorization tests (e.g., verifying HTTP 403 for wrong roles) are essential alongside happy-path tests.', type: 'ESSAY', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'Introduction to Artificial Intelligence & Search',
    subtitle: 'Model state spaces, heuristic search, and rational decision making',
    description: 'Explore foundational AI concepts including uninformed search (BFS/DFS), informed heuristic search (A*), adversarial games, and practical trade-offs in automated reasoning.',
    level: 'INTERMEDIATE',
    requirements: 'Comfort with Python, recursion, queues, and priority queues.',
    category: 'Artificial Intelligence',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-ai-search/640/360.jpg',
    sections: [
      {
        title: 'State-space search and heuristics',
        description: 'Find optimal paths efficiently using informed search.',
        lessons: [
          {
            title: 'Harvard CS50 AI: Lecture 0 — Search (Video)',
            description: 'Direct YouTube lecture from Harvard CS50 AI covering DFS, BFS, Greedy Best-First, A*, and Minimax.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=WbzNRTTrX0g',
            durationSeconds: 3600,
          },
          {
            title: 'Harvard CS50 AI: Lecture 0 Notes (Document)',
            description: 'Direct official CS50 AI Lecture 0 notes on state-space search, heuristics, and adversarial games.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://cs50.harvard.edu/ai/notes/0/',
          },
          {
            title: 'Understanding A* search and admissible heuristics',
            description: 'Balance actual path cost g(n) with estimated remaining cost h(n).',
            content: `Uninformed search algorithms such as BFS guarantee shortest paths in unweighted graphs but expand states blindly in every direction. A* search improves efficiency by prioritizing nodes with the lowest f(n) = g(n) + h(n), where g(n) is the exact cost from the start and h(n) estimates the remaining distance to the goal.\n\nFor A* to guarantee an optimal solution, the heuristic h(n) must be admissible—meaning it never overestimates the true remaining cost. Designing a tighter admissible heuristic dramatically reduces explored states while preserving optimality.\n\nTry it: explain why Manhattan distance is admissible on a 4-directional grid without diagonal moves.`,
          },
        ],
      },
      {
        title: 'Knowledge representation and logical inference',
        description: 'Encode facts and derive new conclusions with propositional logic.',
        lessons: [
          {
            title: 'Harvard CS50 AI: Lecture 1 — Knowledge (Video)',
            description: 'Direct YouTube lecture from Harvard CS50 AI covering propositional logic, model checking, and inference rules.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=HWQLez87vqM',
            durationSeconds: 3600,
          },
          {
            title: 'Harvard CS50 AI: Lecture 1 Notes (Document)',
            description: 'Direct official CS50 AI Lecture 1 notes on knowledge bases, entailment, resolution, and first-order logic.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://cs50.harvard.edu/ai/notes/1/',
          },
          {
            title: 'Propositional logic and model checking',
            description: 'Verify whether a knowledge base entails a query sentence.',
            content: `A knowledge-based agent stores known facts as logical sentences inside a knowledge base (KB) and uses inference algorithms to determine whether a query is entailed (KB |= alpha). Propositional logic combines atomic symbols using logical connectives such as NOT, AND, OR, implication, and biconditional.\n\nModel checking enumerates every possible truth assignment to all propositional symbols and confirms that alpha holds in every world where KB is true. While conceptually straightforward, model checking scales exponentially (2^n), motivating resolution and conjunctive normal form (CNF) in larger systems.\n\nTry it: construct a three-variable truth table to test whether (P -> Q) AND P entails Q.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'AI search fundamentals check', mode: 'PRACTICE', description: 'Verify BFS, DFS, and A* admissibility.',
        questions: [
          { content: 'What makes a heuristic h(n) admissible in A* search?', options: ['It never overestimates the true remaining cost to the goal', 'It always returns zero', 'It uses random weights'], answer: 'It never overestimates the true remaining cost to the goal', explanation: 'Admissibility guarantees A* will find an optimal path when expanding states by lowest f(n).', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'Cybersecurity Fundamentals & Account Protection',
    subtitle: 'Defend web apps against brute-force, session hijacking, and injection',
    description: 'Learn practical defensive security principles for modern web platforms: password hashing with BCrypt, JWT revocation, rate limiting, least-privilege RBAC, and URL/input sanitization.',
    level: 'BEGINNER',
    requirements: 'Basic understanding of web logins, cookies, and HTTP requests.',
    category: 'Cybersecurity',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-cybersecurity/640/360.jpg',
    sections: [
      {
        title: 'Securing accounts and sessions',
        description: 'Protect credentials, tokens, and authorization boundaries.',
        lessons: [
          {
            title: 'Harvard CS50 Cybersecurity: Lecture 0 — Securing Accounts (Video)',
            description: 'Direct YouTube lecture from Harvard CS50 Cybersecurity on passwords, hashing, brute-force defense, and MFA.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=kUovJpWqEMk',
            durationSeconds: 3600,
          },
          {
            title: 'Harvard CS50 Cybersecurity: Lecture 0 Notes (Document)',
            description: 'Direct official CS50 Cybersecurity Lecture 0 notes on authentication, MFA, SSO, and password policies.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://cs50.harvard.edu/cybersecurity/notes/0/',
          },
          {
            title: 'BCrypt hashing, rate limiting, and token revocation',
            description: 'Combine slow password hashing with active abuse throttling.',
            content: `Plaintext or fast-hashed (MD5/SHA-1) passwords can be cracked at billions of guesses per second if a database leaks. Adaptive algorithms like BCrypt automatically salt each password and enforce deliberate computational cost to slow offline attacks.\n\nFor online brute-force attempts, apply per-key rate limiting (returning HTTP 429 Too Many Requests after repeated failures). When using stateless JWTs, include a server-tracked auth_version claim so logging out, resetting a password, or suspending an account revokes existing tokens immediately.\n\nTry it: explain why BCrypt intentionally takes ~100ms per login while read APIs target under 30ms.`,
          },
        ],
      },
      {
        title: 'Securing data, hashing, and encryption',
        description: 'Protect data at rest and in transit using modern cryptography.',
        lessons: [
          {
            title: 'Harvard CS50 Cybersecurity: Lecture 1 — Securing Data (Video)',
            description: 'Direct YouTube lecture from Harvard CS50 Cybersecurity covering hashing, salting, symmetric/public-key encryption, and passkeys.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=X3DVaMnl5n8',
            durationSeconds: 3600,
          },
          {
            title: 'Harvard CS50 Cybersecurity: Lecture 1 Notes (Document)',
            description: 'Direct official CS50 Cybersecurity Lecture 1 notes on cryptography, digital signatures, and TLS encryption.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://cs50.harvard.edu/cybersecurity/notes/1/',
          },
          {
            title: 'Encryption in transit (TLS) and payload integrity (SHA-256)',
            description: 'Ensure confidentiality on the wire and detect tampered offline payloads.',
            content: `Transport Layer Security (TLS / HTTPS) encrypts HTTP requests between browser and server so network intermediaries cannot inspect JWTs, passwords, or private assessment answers. HTTPS is also a mandatory browser prerequisite for registering production Service Workers in a Progressive Web App.\n\nCryptographic hash functions such as SHA-256 produce deterministic fixed-length digests. Comparing the SHA-256 digest of an offline sync payload against a previously stored operation receipt allows a server to distinguish safe Lost-ACK retries (DUPLICATE) from tampered payload reuse (HTTP 409).\n\nTry it: explain why SHA-256 is appropriate for payload integrity digests whereas BCrypt is required for password storage.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'Web security checkpoint', mode: 'GRADED', description: 'Evaluate password hashing and session revocation defenses.', maxAttempts: 1, timeLimitMinutes: 20,
        questions: [
          { content: 'Which HTTP status code signals that a client triggered brute-force rate limiting?', options: ['429 Too Many Requests', '200 OK', '301 Moved Permanently'], answer: '429 Too Many Requests', explanation: 'HTTP 429 informs clients they have exceeded the allowed request rate.', points: 5 },
          { content: 'Explain how a persisted auth_version counter solves stateless JWT revocation when a user resets their password.', type: 'ESSAY', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'Relational Database Design & Normalization',
    subtitle: 'Model entities, foreign keys, and constraints that prevent corruption',
    description: 'Go beyond basic SELECT queries to design clean relational schemas: primary and foreign keys, one-to-many and many-to-many join tables, normalization, and Flyway schema migrations.',
    level: 'INTERMEDIATE',
    requirements: 'Basic SQL querying experience (SELECT, WHERE, JOIN).',
    category: 'Data & Analytics',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-db-design/640/360.jpg',
    sections: [
      {
        title: 'Relating tables and enforcing integrity',
        description: 'Use foreign keys and unique constraints to guarantee clean data.',
        lessons: [
          {
            title: 'Harvard CS50 SQL: Lecture 1 — Relating (Video)',
            description: 'Direct YouTube lecture from Harvard CS50 SQL on entity relationships, keys, subqueries, and joins.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=_2t18Hy9Z0Y',
            durationSeconds: 3600,
          },
          {
            title: 'Harvard CS50 SQL: Relating & Keys Notes (Document)',
            description: 'Direct official CS50 SQL Lecture 1 notes on ERDs, primary keys, foreign keys, and normalization.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://cs50.harvard.edu/sql/notes/1/',
          },
          {
            title: 'Why database constraints matter alongside application checks',
            description: 'Protect invariants under concurrent writes with UNIQUE and CHECK constraints.',
            content: `Application-level checks alone cannot prevent race conditions when two requests arrive at the exact same millisecond. Defining UNIQUE constraints—such as (user_id, course_id) on enrolments or (user_id, operation_id) on sync receipts—guarantees integrity directly inside PostgreSQL.\n\nManage every schema change through versioned, immutable migration files (such as Flyway V1 through V22) with automatic DDL disabled in production. Versioned migrations ensure every developer, CI runner, and production host executes the exact same schema history.\n\nTry it: explain why setting hibernate.ddl-auto=none with Flyway migrations is safer than ddl-auto=update in production.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'Database design review', mode: 'PRACTICE', description: 'Verify relational keys and migration discipline.',
        questions: [
          { content: 'What prevents two simultaneous enrolment requests from creating duplicate enrolment rows?', options: ['A database UNIQUE constraint on (user_id, course_id)', 'Disabling the button in CSS only', 'Logging a warning'], answer: 'A database UNIQUE constraint on (user_id, course_id)', explanation: 'Database-level uniqueness enforces atomic integrity even under concurrent API requests.', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'TypeScript for Scalable Frontend Apps',
    subtitle: 'Catch contract mismatches at compile time with strong typing',
    description: 'Use TypeScript interfaces, union types, generics, and strict compiler checks to align frontend components safely with versioned REST API DTOs.',
    level: 'ADVANCED',
    requirements: 'Comfortable with modern JavaScript (ES2022+) and React basics.',
    category: 'Web Development',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-typescript/640/360.jpg',
    sections: [
      {
        title: 'Generics and API contract typing',
        description: 'Model paginated responses and discriminated unions cleanly.',
        lessons: [
          {
            title: 'TypeScript Fundamentals & Type System Lecture (Video)',
            description: 'Direct YouTube lecture covering TypeScript interfaces, generics, union types, and compiler checks.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=BCg4U1FzODs',
            durationSeconds: 3000,
          },
          {
            title: 'TypeScript Official Handbook: Generics (Document)',
            description: 'Official TypeScript reference covering generic functions, interfaces, and type constraints.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://www.typescriptlang.org/docs/handbook/2/generics.html',
          },
          {
            title: 'TypeScript Official Handbook: Conditional Types (Document)',
            description: 'Official TypeScript guide to conditional and mapped types for advanced libraries.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://www.typescriptlang.org/docs/handbook/2/conditional-types.html',
          },
          {
            title: 'Modeling API states with discriminated unions',
            description: 'Make impossible UI states unrepresentable at compile time.',
            content: `Representing async UI state with separate booleans like isLoading, isError, and data often produces impossible combinations such as loading=true and error="Failed" simultaneously. A discriminated union—such as { status: 'loading' } | { status: 'error'; message: string } | { status: 'ready'; data: T }—forces TypeScript to verify every branch exhaustively.\n\nCombining strict TypeScript compilation (tsc -b) with ESLint catches renamed backend fields and nullability bugs before code ever reaches the browser.\n\nTry it: refactor a component with three separate boolean flags into a single discriminated union type.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'TypeScript typing check', mode: 'PRACTICE', description: 'Verify generics and discriminated union patterns.',
        questions: [
          { content: 'What is the main advantage of a discriminated union for async UI state?', options: ['It prevents invalid combinations like loading and error being true together', 'It removes the need for HTTP requests', 'It makes CSS files smaller'], answer: 'It prevents invalid combinations like loading and error being true together', explanation: 'Each union member carries only the fields valid for that specific state.', points: 5 },
        ],
      },
    ],
  },
  {
    title: 'UI/UX Design & Usability Heuristics',
    subtitle: 'Evaluate and refine interfaces using proven usability principles',
    description: 'Apply Nielsen’s ten usability heuristics, visual hierarchy, clear error recovery, and rapid usability testing to build intuitive learning workflows across desktop and mobile.',
    level: 'BEGINNER',
    requirements: 'No prior design background needed.',
    category: 'Inclusive Design',
    thumbnailUrl: 'https://picsum.photos/seed/la-demo-ui-ux/640/360.jpg',
    sections: [
      {
        title: 'Usability heuristics and visual clarity',
        description: 'Spot friction early and design clear feedback.',
        lessons: [
          {
            title: 'Harvard CS50W: Lecture 6 — User Interfaces (Video)',
            description: 'Direct YouTube lecture from Harvard CS50W covering interactive UI design, state, and responsiveness.',
            contentType: 'VIDEO',
            contentUrl: 'https://www.youtube.com/watch?v=qO8rXmQxs5A',
            durationSeconds: 3600,
          },
          {
            title: 'Nielsen Norman Group: 10 Usability Heuristics (Document)',
            description: 'Classic industry reference on visibility of system status, error prevention, and consistency.',
            contentType: 'DOCUMENT',
            contentUrl: 'https://www.nngroup.com/articles/ten-usability-heuristics/',
          },
          {
            title: 'W3C Presentations on Web Standards & UX (Slides)',
            description: 'Official W3C presentation archive on accessible, consistent web user experiences.',
            contentType: 'SLIDES',
            contentUrl: 'https://www.w3.org/2005/Talks/',
          },
          {
            title: 'Visibility of system status and error recovery',
            description: 'Always tell learners what happened and how to proceed.',
            content: `Learners lose confidence quickly when clicking a button produces silence or a cryptic code. Good interfaces continuously communicate system status: showing an Offline badge when connectivity drops, a Saved indicator when an assessment draft autosaves, and a clear banner when queued progress finishes syncing.\n\nWhen errors occur, write plain-language explanations that state what went wrong and what action the user can take next—never blame the user or expose raw stack traces.\n\nTry it: evaluate a login error message and rewrite it so it is polite, specific, and screen-reader accessible.`,
          },
        ],
      },
    ],
    assessments: [
      {
        title: 'Usability heuristics check', mode: 'PRACTICE', description: 'Review core UX heuristics for learning platforms.',
        questions: [
          { content: 'Showing an "Offline — changes queued for sync" badge best illustrates which usability heuristic?', options: ['Visibility of system status', 'Aesthetic minimalism only', 'Hidden shortcuts'], answer: 'Visibility of system status', explanation: 'Users should always be informed about what the system is doing through timely feedback.', points: 5 },
        ],
      },
    ],
  },
];
