import { CLIP_TRAILER, doc, section, slides, text, thumbnail, video } from './lesson-kit.mjs';

export const dataCourses = [
  {
    title: '[Demo] Python for Data Analysis',
    subtitle: 'Clean, explore and summarise real tables with pandas',
    description:
      'Learn the everyday workflow of a data analyst: load a table, fix messy values, group and aggregate, and '
      + 'present the result. Every lesson uses small datasets so you can follow along on any laptop.',
    requirements: 'Basic Python (variables, loops, functions). No statistics background required.',
    level: 'INTERMEDIATE',
    category: 'Data',
    owner: 'demo_instructor2',
    publish: true,
    thumbnailUrl: thumbnail('python-data'),
    sections: [
      section('Working with tables', 'DataFrames, columns and filtering.',
        video('Loading a CSV file', 'Read data and inspect its shape and types.'),
        doc('10 minutes to pandas', 'The official quick tour.', 'https://pandas.pydata.org/docs/user_guide/10min.html'),
        text('Reading a DataFrame', 'What the first five rows tell you.',
          'Start every analysis with the shape, the column types and the number of missing values. '
          + 'Surprises found here are cheap to fix; the same surprises found in a chart are expensive.'),
      ),
      section('Cleaning and summarising', 'Missing values, grouping and aggregation.',
        video('Group, aggregate, repeat', 'Turn rows into a summary table.', CLIP_TRAILER),
        slides('Cleaning checklist', 'A one-page checklist to apply before any analysis.',
          'https://www.w3.org/2005/Talks/'),
        text('Deciding what to do with missing data', 'Drop, fill or keep.',
          'Dropping rows is safe only when the missing values are rare and unrelated to the question. '
          + 'Filling with a mean hides variation, so record which values were filled.'),
      ),
    ],
  },
  {
    title: '[Demo] Introduction to Machine Learning',
    subtitle: 'From a labelled table to a model you can evaluate',
    description:
      'Understand how supervised learning works without heavy mathematics. You will split data honestly, fit a '
      + 'simple classifier, and measure whether it generalises. This course is a work in progress.',
    requirements: 'Python for Data Analysis or equivalent, and comfort reading charts.',
    level: 'ADVANCED',
    category: 'Data',
    owner: 'demo_instructor1',
    publish: false, // Stays a draft so the instructor area has something left to publish in the demo.
    thumbnailUrl: thumbnail('machine-learning'),
    sections: [
      section('Foundations', 'The vocabulary used in the rest of the course.',
        video('What is a model?', 'Inputs, outputs and parameters.'),
        text('Training and test sets', 'Why you never grade a model on data it has seen.',
          'A model that memorises its training rows scores perfectly and predicts badly. '
          + 'Hold some data back, fit on the rest and report the score on the held-back part only.'),
      ),
      section('Your first classifier', 'Fit, predict and evaluate.',
        video('Fitting a decision tree', 'Train a small tree and read its rules.', CLIP_TRAILER),
        doc('Decision trees reference', 'How trees are built and where they overfit.',
          'https://scikit-learn.org/stable/modules/tree.html'),
      ),
    ],
  },
];
