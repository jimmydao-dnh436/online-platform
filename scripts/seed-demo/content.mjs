// Original teaching material written for LearnAnywhere. No external media, personal data, or licensed text.
export const categories = [
  { title: 'Data & Analytics', description: 'Practical ways to collect, query, and interpret data.' },
  { title: 'Web Development', description: 'How web applications communicate and stay reliable.' },
  { title: 'Inclusive Design', description: 'Interfaces that work for people with different abilities and devices.' },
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
    sections: [
      {
        title: 'Think in tables',
        description: 'Identify rows, columns, keys, and the question to answer.',
        lessons: [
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
    sections: [
      {
        title: 'Requests with clear meaning',
        description: 'Represent resources and outcomes consistently.',
        lessons: [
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
    sections: [
      {
        title: 'A page people can understand',
        description: 'Give content a meaningful order and name.',
        lessons: [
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
];
