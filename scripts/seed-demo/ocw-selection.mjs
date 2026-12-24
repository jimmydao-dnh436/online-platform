// Which MIT OpenCourseWare courses the catalogue uses and how their lectures are grouped into chapters.
// Hand-written: subtitle, level, requirements and chapter names. Everything else (title, description, picture,
// lecture titles, video URLs, durations, lecturers) comes from OCW through fetch-ocw.mjs.
// A lecture is picked by the file name of its video; `title` is only set where OCW has no usable one.
const numbered = (prefix, suffix, ...numbers) =>
  numbers.map((n) => ({ file: `${prefix}${String(n).padStart(2, '0')}${suffix}` }));

export const SELECTION = [
  {
    slug: '6-0001-introduction-to-computer-science-and-programming-in-python-fall-2016',
    category: 'Programming', level: 'BEGINNER',
    subtitle: 'Learn to think in code and write your first Python programs',
    requirements: 'No programming experience needed. A computer that can run Python 3.',
    chapters: [
      ['Programming foundations', 'Values, branching, loops and strings.', numbered('MIT6_0001F16_Lecture_', '_300k.mp4', 1, 2, 3)],
      ['Functions and data structures', 'Split a problem into functions and store data in the right structure.', numbered('MIT6_0001F16_Lecture_', '_300k.mp4', 4, 5, 6)],
      ['Reliable, reusable code', 'Testing, debugging and object-oriented programming.', numbered('MIT6_0001F16_Lecture_', '_300k.mp4', 7, 8, 9)],
    ],
  },
  {
    slug: '6-0002-introduction-to-computational-thinking-and-data-science-fall-2016',
    category: 'Data', level: 'INTERMEDIATE',
    subtitle: 'Use simulation, statistics and machine learning to answer questions with data',
    requirements: 'Basic Python programming, for example Introduction to Computer Science and Programming in Python.',
    chapters: [
      ['Optimization and graphs', 'Model a decision as a problem a program can solve.', numbered('MIT6_0002F16_lec', '_300k.mp4', 1, 2, 3)],
      ['Randomness and simulation', 'Stochastic programs, random walks and Monte Carlo methods.', numbered('MIT6_0002F16_lec', '_300k.mp4', 4, 5, 6, 7)],
      ['Machine learning basics', 'Features, clustering and classification.', numbered('MIT6_0002F16_lec', '_300k.mp4', 11, 12, 13)],
    ],
  },
  {
    slug: '6-006-introduction-to-algorithms-spring-2020',
    category: 'Programming', level: 'INTERMEDIATE',
    subtitle: 'Data structures, sorting and graph search, with the reasoning behind them',
    requirements: 'Comfortable programming in Python and basic discrete mathematics.',
    chapters: [
      ['Data structures and sorting', 'How data is stored decides how fast it can be used.', [
        { file: 'MIT6_006S20_02_04_Lecture_1_300k.mp4' }, { file: 'MIT6_006S20_02_06_Lecture_2_300k.mp4' },
        { file: 'MIT6_006S20_02_11_Lecture_3_300k.mp4' }, { file: 'MIT6_006S20_02_13_Lecture_4_300k.mp4' }]],
      ['Trees and heaps', 'Keep data ordered while it changes.', [
        { file: 'MIT6_006S20_02_25_Lecture_6_300k.mp4' }, { file: 'MIT6_006S20_02_27_Lecture_7_300k.mp4' },
        { file: 'MIT6_006S20_03_03_Lecture_8_300k.mp4' }]],
      ['Graph search', 'Explore graphs and find shortest paths.', [
        { file: 'MIT6_006S20_03_05_Lecture_9_300k.mp4' }, { file: 'MIT6_006S20_03_10_Lecture_10_300k.mp4' },
        { file: 'MIT6_006S20_04_07_Lecture_13_300k.mp4' }]],
    ],
  },
  {
    slug: '6-034-artificial-intelligence-fall-2010',
    category: 'Data', level: 'ADVANCED',
    subtitle: 'Search, reasoning and learning: the ideas behind intelligent systems',
    requirements: 'Programming experience and basic calculus. Familiarity with search algorithms helps.',
    chapters: [
      ['Reasoning and search', 'Goal trees, optimal search and games.', numbered('MIT6_034F10_lec', '_300k.mp4', 1, 2, 4, 5, 6)],
      ['Learning', 'From nearest neighbours to neural nets and support vector machines.', [
        ...numbered('MIT6_034F10_lec', '_300k.mp4', 10, 11), { file: 'MIT6_034F10_lec12A_300k.mp4' },
        { file: 'MIT6_034F10_lec12B_300k.mp4' }, ...numbered('MIT6_034F10_lec', '_300k.mp4', 16)]],
    ],
  },
  {
    slug: '18-06-linear-algebra-spring-2010',
    category: 'Mathematics', level: 'INTERMEDIATE',
    subtitle: 'Matrices, vector spaces and eigenvalues explained from the ground up',
    requirements: 'High-school algebra. Some calculus is helpful.',
    chapters: [
      ['Solving linear equations', 'Elimination, matrix multiplication and inverses.', numbered('', '.mp4', 1, 2, 3, 4)],
      ['Vector spaces', 'Column space, nullspace, basis and dimension.', numbered('', '.mp4', 6, 7, 9, 10)],
      ['Orthogonality and eigenvalues', 'Projections, least squares and diagonalization.', numbered('', '.mp4', 15, 16, 21, 22)],
    ],
  },
  {
    slug: '6-042j-mathematics-for-computer-science-fall-2010',
    category: 'Mathematics', level: 'INTERMEDIATE',
    subtitle: 'Proofs, graphs and probability for people who write software',
    requirements: 'Single-variable calculus.',
    chapters: [
      ['Proofs and number theory', 'Write a convincing argument, then use it.', numbered('MIT6_042JF10_lec', '_300k.mp4', 1, 2, 3, 4)],
      ['Graphs', 'Coloring, matching and spanning trees.', numbered('MIT6_042JF10_lec', '_300k.mp4', 6, 7, 8)],
      ['Counting and probability', 'From counting rules to random variables.', numbered('MIT6_042JF10_lec', '_300k.mp4', 16, 18, 19, 21)],
    ],
  },
  {
    slug: '15-401-finance-theory-i-fall-2008',
    category: 'Business', level: 'ADVANCED',
    subtitle: 'How to value bonds, shares and options, and how risk is priced',
    requirements: 'Basic algebra and statistics.',
    chapters: [
      ['The value of money over time', 'Compare cash today with cash later.', [
        { file: 'MIT15_401F08_ses01_300k.mp4' },
        { file: 'MIT15_401F08_ses02_300k.mp4', title: 'Present Value Relations, Part I' },
        { file: 'MIT15_401F08_ses03_300k.mp4', title: 'Present Value Relations, Part II' }]],
      ['Bonds, shares and options', 'Price the main types of securities.', [
        // One recording: OCW lists it under both topics.
        { file: 'MIT15_401F08_ses04_300k.mp4', title: 'Present Value Relations, Part III, and Fixed-Income Securities, Part I' },
        { file: 'MIT15_401F08_ses05_300k.mp4', title: 'Fixed-Income Securities, Part II' },
        { file: 'MIT15_401F08_ses08_300k.mp4' },
        { file: 'MIT15_401F08_ses11_300k.mp4', title: 'Options, Part II' }]],
      ['Risk and portfolios', 'Measure risk and combine investments.', [
        { file: 'MIT15_401F08_ses14_300k.mp4', title: 'Portfolio Theory, Part II' },
        { file: 'MIT15_401F08_ses16_300k.mp4', title: 'The CAPM and APT, Part II' }]],
    ],
  },
  {
    slug: '6-858-computer-systems-security-fall-2014',
    category: 'Programming', level: 'ADVANCED',
    subtitle: 'How real systems are attacked and how to design them to resist it',
    requirements: 'Experience with systems programming and computer networks.',
    chapters: [
      ['Threats and memory safety', 'Threat models, control hijacking and defenses.', numbered('MIT6_858F14_lec', '_300k.mp4', 1, 2, 3, 4)],
      ['Web and network security', 'The browser security model, network attacks and HTTPS.', numbered('MIT6_858F14_lec', '_300k.mp4', 8, 9, 12, 14)],
      ['Authentication and privacy', 'Identify users and protect what they do.', numbered('MIT6_858F14_lec', '_300k.mp4', 17, 18, 19)],
    ],
  },
];
