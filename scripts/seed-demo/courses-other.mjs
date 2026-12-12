import { CLIP_TRAILER, doc, section, slides, text, thumbnail, video } from './lesson-kit.mjs';

export const otherCourses = [
  {
    title: '[Demo] UI Design Fundamentals',
    subtitle: 'Layout, colour and accessible interfaces for beginners',
    description:
      'Learn the small set of principles behind interfaces that feel clear: hierarchy, spacing, contrast and '
      + 'consistency. Each lesson ends with a short exercise you can apply to your own project.',
    requirements: 'No design experience needed. Any drawing or prototyping tool you already like.',
    level: 'BEGINNER',
    category: 'Design',
    owner: 'demo_instructor2',
    publish: true,
    thumbnailUrl: thumbnail('ui-design'),
    sections: [
      section('Principles of clear interfaces', 'Hierarchy, spacing and consistency.',
        video('Visual hierarchy in five minutes', 'Guide the eye with size, weight and position.'),
        text('Spacing as a system', 'Choose a scale once and reuse it.',
          'Pick a base unit, for example 8 pixels, and build every margin and padding from multiples of it. '
          + 'Consistent spacing makes related items group together without needing borders.'),
      ),
      section('Colour, contrast and accessibility', 'Design that everyone can read.',
        video('Contrast you can measure', 'Check text against its background.', CLIP_TRAILER),
        slides('Accessibility at a glance', 'W3C presentations on inclusive design.',
          'https://www.w3.org/WAI/presentations/'),
        doc('WCAG 2.2 quick reference', 'The success criteria in one page.', 'https://www.w3.org/TR/WCAG22/'),
      ),
      section('Evaluating a design', 'Find problems before users do.',
        doc('Ten usability heuristics', 'The classic checklist for reviewing an interface.',
          'https://www.nngroup.com/articles/ten-usability-heuristics/'),
        text('Running a five-minute hallway test', 'Ask a colleague to complete one task.',
          'Give one person one task and stay silent. Note where they hesitate; hesitation points to the '
          + 'element that needs work.'),
      ),
    ],
  },
  {
    title: '[Demo] English for Professional Communication',
    subtitle: 'Write clear emails and speak with confidence at work',
    description:
      'Practise the English you need on the job: concise emails, polite requests, short updates in meetings and '
      + 'giving feedback. Lessons mix short videos, reading and writing tasks.',
    requirements: 'Pre-intermediate English (around B1). A willingness to write short texts each lesson.',
    level: 'INTERMEDIATE',
    category: 'Languages',
    owner: 'demo_instructor2',
    publish: true,
    thumbnailUrl: thumbnail('english'),
    sections: [
      section('Writing effective emails', 'Say what you need in the first two lines.',
        video('Structure of a good email', 'Subject, request, detail, next step.'),
        text('Polite but direct requests', 'Replace vague wording with a clear ask.',
          'Instead of "I was wondering if maybe you could", write "Could you send me the report by Friday?" '
          + 'The second sentence is shorter, still polite and tells the reader what to do and when.',
          'End with a next step: "I will call you on Monday to confirm." The reader knows what happens next.'),
      ),
      section('Speaking in meetings', 'Short, structured contributions.',
        video('Giving a 30-second update', 'Context, progress, blocker.', CLIP_TRAILER),
        doc('Six Minute English', 'Short BBC listening practice with transcripts.',
          'https://www.bbc.co.uk/learningenglish/english/features/6-minute-english'),
      ),
    ],
  },
];
