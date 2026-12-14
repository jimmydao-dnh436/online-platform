import { CLIP_TRAILER, doc, section, slides, text, thumbnail, video } from './lesson-kit.mjs';

// Twelve more catalogue courses so the course list, the admin course table and the instructor area look like
// a platform in use. Same rules as the other course files: original text, public reference links only.
export const moreCourses = [
  {
    title: '[Demo] Java Programming from Zero',
    subtitle: 'Variables, control flow and classes for complete beginners',
    description:
      'Write and run your first Java programs step by step. The course starts with values and decisions, moves on '
      + 'to loops and methods, and ends with a small console application built from your own classes.',
    requirements: 'No programming experience needed. A computer that can install the JDK, or an online Java editor.',
    level: 'BEGINNER',
    category: 'Programming',
    owner: 'demo_instructor1',
    publish: true,
    thumbnailUrl: thumbnail('java'),
    sections: [
      section('First programs', 'Values, variables and printing results.',
        video('Hello, Java', 'Compile and run a one-line program.'),
        text('Variables and types', 'int, double, boolean and String.',
          'A variable is a named box with a fixed type. The type decides which values fit in the box and which '
          + 'operations make sense: you can add two int values, but not an int and a boolean.',
          'Choose names that say what the value means, such as totalPrice, not what it is, such as number1.'),
        doc('Learn Java on dev.java', 'The official learning path for the language.', 'https://dev.java/learn/'),
      ),
      section('Making decisions and repeating work', 'if, switch, for and while.',
        video('Conditions in practice', 'Branch on user input.', CLIP_TRAILER),
        text('Choosing the right loop', 'for when you know the count, while when you do not.',
          'Use a for loop when the number of repetitions is known before the loop starts, for example once per '
          + 'item in a list. Use while when the loop ends on a condition you only learn inside it.'),
      ),
      section('Methods and classes', 'Split a program into small, testable parts.',
        video('Writing your first method', 'Parameters, return values and naming.'),
        text('From methods to classes', 'Group data with the code that uses it.',
          'When several methods keep passing the same values around, those values probably belong together in a '
          + 'class. The class then offers methods that work on its own fields.'),
      ),
    ],
  },
  {
    title: '[Demo] Git and GitHub for Teams',
    subtitle: 'Branches, pull requests and reviews without the fear',
    description:
      'Learn the everyday Git workflow used by student and professional teams: commit small changes, work on a '
      + 'branch, open a pull request and resolve a conflict calmly.',
    requirements: 'Basic use of a terminal. Git installed on your computer and a free GitHub account.',
    level: 'BEGINNER',
    category: 'Programming',
    owner: 'demo_instructor3',
    publish: true,
    thumbnailUrl: thumbnail('git'),
    sections: [
      section('Working alone with Git', 'Commits, history and undoing mistakes.',
        video('What a commit really is', 'A snapshot with a message and a parent.'),
        text('Writing a good commit message', 'Say what changed and why.',
          'A good message starts with a short summary in the imperative mood, such as "Add login form", followed by '
          + 'a blank line and the reason for the change. Reviewers read the why far more often than the what.'),
        doc('Pro Git book', 'The free reference book about Git.', 'https://git-scm.com/book/en/v2'),
      ),
      section('Working together on GitHub', 'Branches, pull requests and reviews.',
        video('Opening a pull request', 'From a pushed branch to a review request.', CLIP_TRAILER),
        text('Resolving a merge conflict', 'Read both sides before choosing.',
          'A conflict means two people changed the same lines. Open the file, read both versions, keep the result '
          + 'that is correct for the project, then run the tests before you commit the merge.'),
        doc('About pull requests', 'GitHub documentation on proposing changes.',
          'https://docs.github.com/en/pull-requests'),
      ),
    ],
  },
  {
    title: '[Demo] REST API Design with Spring Boot',
    subtitle: 'Resources, status codes and validation that clients can rely on',
    description:
      'Design and build a small REST API with Spring Boot. You will model resources, choose correct HTTP status '
      + 'codes, validate input and return error responses that a frontend developer can actually use.',
    requirements: 'Java basics (classes and methods) and a little experience with HTTP requests.',
    level: 'INTERMEDIATE',
    category: 'Programming',
    owner: 'demo_instructor1',
    publish: true,
    thumbnailUrl: thumbnail('rest-api'),
    sections: [
      section('Thinking in resources', 'URLs, methods and representations.',
        video('Resources and verbs', 'Map actions to GET, POST, PUT, PATCH and DELETE.'),
        doc('HTTP response status codes', 'The MDN reference for every status code.',
          'https://developer.mozilla.org/en-US/docs/Web/HTTP/Reference/Status'),
        text('Nouns in the path, verbs in the method', 'Keep URLs stable.',
          'Name endpoints after the things they manage, such as /courses/{id}/lessons, and let the HTTP method '
          + 'say what happens. A path like /createLesson ties the URL to one action and ages badly.'),
      ),
      section('Building it with Spring Boot', 'Controllers, validation and errors.',
        doc('Building a RESTful web service', 'The official Spring getting-started guide.',
          'https://spring.io/guides/gs/rest-service/'),
        video('Validating a request body', 'Reject bad input before it reaches the service.', CLIP_TRAILER),
        text('Error responses clients can use', 'A stable code beats a long message.',
          'Return a machine-readable code such as COURSE_NOT_FOUND together with a human message. The frontend '
          + 'can branch on the code, and the message can change without breaking anyone.'),
      ),
    ],
  },
  {
    title: '[Demo] SQL for Beginners',
    subtitle: 'Ask questions of a database with SELECT, JOIN and GROUP BY',
    description:
      'Learn to read data from a relational database. Every lesson uses the same small school database, so you '
      + 'can concentrate on the query instead of the data.',
    requirements: 'No database experience needed. Comfort with tables in a spreadsheet helps.',
    level: 'BEGINNER',
    category: 'Data',
    owner: 'demo_instructor3',
    publish: true,
    thumbnailUrl: thumbnail('sql'),
    sections: [
      section('Reading one table', 'SELECT, WHERE and ORDER BY.',
        video('Your first SELECT', 'Pick columns and filter rows.'),
        text('Filtering rows with WHERE', 'Conditions, AND, OR and NULL.',
          'WHERE keeps only the rows for which the condition is true. Remember that a comparison with NULL is never '
          + 'true: use IS NULL or IS NOT NULL to find missing values.'),
        doc('PostgreSQL tutorial', 'The official introduction to SQL in PostgreSQL.',
          'https://www.postgresql.org/docs/current/tutorial.html'),
      ),
      section('Combining and summarising', 'JOIN, GROUP BY and HAVING.',
        video('Joining two tables', 'Match rows through a shared key.', CLIP_TRAILER),
        text('GROUP BY and HAVING', 'Summaries per group, then filter the groups.',
          'GROUP BY turns many rows into one row per group, and aggregate functions such as COUNT and AVG describe '
          + 'each group. WHERE filters rows before grouping; HAVING filters the groups afterwards.'),
        text('Reading a query plan', 'Why the same result can be fast or slow.',
          'The database decides how to run a query. EXPLAIN shows that plan, which tells you whether an index is '
          + 'used or every row is read.'),
      ),
    ],
  },
  {
    title: '[Demo] Data Visualisation Essentials',
    subtitle: 'Choose the chart that answers the question',
    description:
      'Turn numbers into charts that people understand at a glance. You will learn which chart fits which '
      + 'question, how to label it honestly and how to avoid the most common misleading designs.',
    requirements: 'Basic spreadsheet skills. Python for Data Analysis is useful but not required.',
    level: 'INTERMEDIATE',
    category: 'Data',
    owner: 'demo_instructor2',
    publish: true,
    thumbnailUrl: thumbnail('data-viz'),
    sections: [
      section('Choosing a chart', 'Comparison, trend, distribution and part-to-whole.',
        video('One question, one chart', 'Start from what the reader needs to know.'),
        text('Bars for comparison, lines for time', 'Two rules that cover most charts.',
          'Use bars to compare categories and lines to show change over time. Start bar axes at zero; a cut axis '
          + 'makes small differences look large.'),
      ),
      section('Making charts honest and readable', 'Labels, colour and accessibility.',
        video('Labels instead of legends', 'Put names next to the data.', CLIP_TRAILER),
        doc('Matplotlib user guide', 'Reference for building charts in Python.',
          'https://matplotlib.org/stable/users/index.html'),
        text('Colour with a purpose', 'Highlight one thing, mute the rest.',
          'Give the series you want readers to notice a strong colour and draw the others in grey. Never rely on '
          + 'colour alone; add labels or patterns so the chart still works for colour-blind readers.'),
      ),
    ],
  },
  {
    title: '[Demo] Mobile App Prototyping',
    subtitle: 'From paper sketches to a clickable prototype',
    description:
      'Plan a mobile app screen by screen before writing code. You will sketch flows, build a clickable prototype '
      + 'and test it with real users in a single afternoon.',
    requirements: 'UI Design Fundamentals or similar experience. Any prototyping tool, or paper and pen.',
    level: 'INTERMEDIATE',
    category: 'Design',
    owner: 'demo_instructor2',
    publish: true,
    thumbnailUrl: thumbnail('mobile-prototype'),
    sections: [
      section('Sketching the flow', 'Screens, states and navigation.',
        video('Paper prototypes in ten minutes', 'Fast sketches that are cheap to throw away.'),
        text('Designing for the thumb', 'Put frequent actions within reach.',
          'On a phone, the bottom of the screen is the easiest area to reach with one hand. Place the main action '
          + 'there and keep destructive actions away from it.'),
        doc('Material Design 3', 'Google design guidance for Android apps.', 'https://m3.material.io/'),
      ),
      section('Testing a prototype', 'Learn from five users.',
        video('Running a prototype test', 'Give a task, stay quiet, take notes.', CLIP_TRAILER),
        doc('Human Interface Guidelines', 'Apple design guidance for iOS apps.',
          'https://developer.apple.com/design/human-interface-guidelines/'),
        text('Turning notes into changes', 'Fix the problems most users hit.',
          'Group your notes by screen and count how many testers hit each problem. Fix the issues most people met '
          + 'first, then test again with new users.'),
      ),
    ],
  },
  {
    title: '[Demo] IELTS Writing Task 2 Strategies',
    subtitle: 'Plan, write and check an opinion essay in 40 minutes',
    description:
      'Learn a repeatable method for IELTS Writing Task 2: understand the question, plan a clear position, '
      + 'write well-linked paragraphs and check your work before the time runs out.',
    requirements: 'English at about B1 level or higher.',
    level: 'INTERMEDIATE',
    category: 'Languages',
    owner: 'demo_instructor3',
    publish: true,
    thumbnailUrl: thumbnail('ielts'),
    sections: [
      section('Understanding the task', 'Question types and what examiners look for.',
        video('Four question types', 'Opinion, discussion, problem-solution and two-part questions.'),
        text('Answering the exact question', 'Underline the key words first.',
          'Many essays lose marks because they answer a similar question instead of the one on the paper. '
          + 'Underline the topic and the instruction words, and check your plan against them.'),
        doc('About the IELTS test', 'Official information about the test format.', 'https://www.ielts.org/'),
      ),
      section('Writing and checking', 'Paragraphs, linking and timing.',
        video('A four-paragraph plan', 'Introduction, two body paragraphs and a conclusion.', CLIP_TRAILER),
        text('Linking ideas naturally', 'Use connectors with care.',
          'Linking words such as however and as a result help the reader, but too many sound mechanical. '
          + 'One clear connector per idea is usually enough.'),
        text('The five-minute check', 'Look for your own common mistakes.',
          'Keep the last five minutes for checking. Read once for meaning and once for your personal list of '
          + 'mistakes, such as articles or verb endings.'),
      ),
    ],
  },
  {
    title: '[Demo] Japanese for Beginners: Hiragana and Katakana',
    subtitle: 'Read and write the two Japanese syllabaries',
    description:
      'Learn to read and write all hiragana and katakana characters with short daily practice. By the end you '
      + 'can read simple words, signs and menus.',
    requirements: 'No prior Japanese needed. Ten minutes a day for practice.',
    level: 'BEGINNER',
    category: 'Languages',
    owner: 'demo_instructor3',
    publish: true,
    thumbnailUrl: thumbnail('japanese'),
    sections: [
      section('Hiragana', 'The basic Japanese syllabary.',
        video('The five vowels', 'a, i, u, e, o and how to write them.'),
        doc('Hiragana overview', 'The full chart with stroke information.', 'https://en.wikipedia.org/wiki/Hiragana'),
        text('Practising with flashcards', 'Short sessions beat long ones.',
          'Review a few characters every day instead of all of them once a week. Say each sound aloud while you '
          + 'write it so that reading and writing support each other.'),
      ),
      section('Katakana', 'Characters for loanwords and names.',
        video('Reading loanwords', 'Coffee, computer and other borrowed words.', CLIP_TRAILER),
        doc('Katakana overview', 'The full chart and its uses.', 'https://en.wikipedia.org/wiki/Katakana'),
      ),
    ],
  },
  {
    title: '[Demo] Personal Finance Basics',
    subtitle: 'Budget, save and understand interest',
    description:
      'Take control of your money with simple, practical habits: track spending, build an emergency fund and '
      + 'understand how interest works for and against you.',
    requirements: 'No finance background needed. A spreadsheet or a notebook.',
    level: 'BEGINNER',
    category: 'Business',
    owner: 'demo_instructor2',
    publish: true,
    thumbnailUrl: thumbnail('finance'),
    sections: [
      section('Budgeting', 'Know where your money goes.',
        video('A budget in one page', 'Income, fixed costs and everything else.'),
        text('The 50/30/20 starting point', 'A simple split you can adjust.',
          'One common starting point is to plan about half of your income for needs, a third for wants and the '
          + 'rest for saving. Treat it as a first draft and adjust it to your real costs.'),
      ),
      section('Saving and interest', 'Make time work for you.',
        video('How compound interest grows', 'Interest earned on interest.', CLIP_TRAILER),
        doc('Compound interest explained', 'Formula and worked examples.', 'https://en.wikipedia.org/wiki/Compound_interest'),
        text('Building an emergency fund', 'Save before you invest.',
          'An emergency fund covers unexpected costs without debt. Many people aim for a few months of essential '
          + 'expenses, built up gradually with an automatic transfer on payday.'),
      ),
    ],
  },
  {
    title: '[Demo] Project Management Fundamentals',
    subtitle: 'Plan, track and deliver team projects on time',
    description:
      'Learn the core tools of project management: define the scope, break work into tasks, estimate, track '
      + 'progress and run short, useful team meetings.',
    requirements: 'Experience working on at least one group project.',
    level: 'INTERMEDIATE',
    category: 'Business',
    owner: 'demo_instructor1',
    publish: true,
    thumbnailUrl: thumbnail('project-management'),
    sections: [
      section('Planning the work', 'Scope, tasks and estimates.',
        video('Writing a scope statement', 'What is in, what is out.'),
        text('Breaking work into tasks', 'Small enough to finish in a day or two.',
          'A task that takes more than a few days hides risk. Split it until each piece has one owner, a clear '
          + 'result and an estimate the owner believes.'),
        doc('The Scrum Guide', 'The official definition of Scrum.', 'https://scrumguides.org/scrum-guide.html'),
      ),
      section('Running the project', 'Tracking, meetings and risks.',
        video('A ten-minute stand-up', 'Done, next and blocked.', CLIP_TRAILER),
        text('Keeping a risk list', 'Write risks down before they happen.',
          'For each risk, note how likely it is, how much it would hurt and who watches it. Review the list every '
          + 'week; most project surprises were on someone\'s mind long before they happened.'),
        slides('Project kick-off template', 'Slides to agree on goals, roles and dates.', 'https://www.w3.org/2005/Talks/'),
      ),
    ],
  },
  {
    title: '[Demo] Statistics for Everyday Decisions',
    subtitle: 'Averages, spread and probability without heavy formulas',
    description:
      'Understand the statistics you meet in news, work and study. You will compare averages, read the spread of '
      + 'data and reason about chance with small, concrete examples.',
    requirements: 'Secondary-school arithmetic.',
    level: 'BEGINNER',
    category: 'Mathematics',
    owner: 'demo_instructor3',
    publish: true,
    thumbnailUrl: thumbnail('statistics'),
    sections: [
      section('Describing data', 'Mean, median and spread.',
        video('Mean or median?', 'When one outlier changes the story.'),
        text('Why spread matters', 'Two groups with the same average can be very different.',
          'An average alone hides how far values are from it. Report a measure of spread, such as the range or the '
          + 'standard deviation, so readers know whether the average is typical.'),
        doc('Statistics and probability', 'Free practice exercises on Khan Academy.',
          'https://www.khanacademy.org/math/statistics-probability'),
      ),
      section('Thinking about chance', 'Probability and samples.',
        video('Probability with coins and dice', 'Count the outcomes.', CLIP_TRAILER),
        text('Small samples, big swings', 'Be careful with few observations.',
          'With only a handful of observations, results jump around a lot by chance. Before trusting a surprising '
          + 'percentage, ask how many people or cases it is based on.'),
      ),
    ],
  },
  {
    title: '[Demo] Discrete Mathematics for Computer Science',
    subtitle: 'Logic, sets, graphs and proofs for programmers',
    description:
      'The mathematical toolbox behind algorithms and data structures: logic, sets, relations, graphs and proof '
      + 'techniques, each linked to a programming example. This course is still being written.',
    requirements: 'Comfort with algebra and some programming experience.',
    level: 'ADVANCED',
    category: 'Mathematics',
    owner: 'demo_instructor1',
    publish: false, // A second draft, so the instructor area shows both draft and published courses.
    thumbnailUrl: thumbnail('discrete-math'),
    sections: [
      section('Logic and proofs', 'Statements, implications and induction.',
        video('Truth tables', 'Evaluate compound statements.'),
        text('Proof by induction', 'A base case and a step.',
          'Induction proves a statement for every natural number: show it holds for the first one, then show that '
          + 'if it holds for n it also holds for n + 1.'),
      ),
      section('Graphs', 'Vertices, edges and paths.',
        doc('Graph theory overview', 'Definitions and common problems.', 'https://en.wikipedia.org/wiki/Graph_theory'),
      ),
    ],
  },
];
