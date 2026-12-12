import { CLIP_TRAILER, doc, section, slides, text, thumbnail, video } from './lesson-kit.mjs';

export const programmingCourses = [
  {
    title: '[Demo] Web Development Basics',
    subtitle: 'Build your first web page with HTML, CSS and JavaScript',
    description:
      'A hands-on introduction to the three languages every website is built on. You will structure content with HTML, '
      + 'style it with CSS and make it interactive with JavaScript, finishing with a small personal landing page.',
    requirements: 'No programming experience needed. A computer with a modern browser and any text editor.',
    level: 'BEGINNER',
    category: 'Programming',
    owner: 'demo_instructor1',
    publish: true,
    thumbnailUrl: thumbnail('web'),
    sections: [
      section('Structuring content with HTML', 'Learn how a page is described with elements and attributes.',
        video('How the web works', 'What happens between typing an address and seeing a page.'),
        doc('HTML elements reference', 'The MDN guide to structuring content.',
          'https://developer.mozilla.org/en-US/docs/Learn_web_development/Core/Structuring_content'),
        text('Writing semantic markup', 'Why the choice of element matters.',
          'Semantic elements such as header, nav, main and footer describe the role of each part of a page. '
          + 'Browsers, search engines and screen readers all rely on that meaning.',
          'Prefer a button for actions and an anchor for navigation. Styling a div to look like a button loses '
          + 'keyboard support and the correct announcement for assistive technology.'),
      ),
      section('Styling with CSS', 'Colours, spacing and layout.',
        video('Selectors and the cascade', 'How the browser decides which rule wins.', CLIP_TRAILER),
        slides('Box model and layout cheat sheet', 'Margin, border, padding, flexbox and grid on one page.',
          'https://www.w3.org/2005/Talks/'),
        doc('CSS styling basics', 'Practice exercises from MDN.',
          'https://developer.mozilla.org/en-US/docs/Learn_web_development/Core/Styling_basics'),
      ),
      section('Adding behaviour with JavaScript', 'Variables, functions and reacting to clicks.',
        video('Your first script', 'Variables, functions and the browser console.'),
        text('Events in plain words', 'Connect user actions to code.',
          'An event is a signal that something happened: a click, a key press or a finished download. '
          + 'You register a function, called a listener, and the browser calls it when the event occurs.',
          'Keep listeners small. Read what the user did, update the page and return; long work belongs in '
          + 'separate functions that are easy to test.'),
        doc('What is JavaScript?', 'MDN overview and first steps.',
          'https://developer.mozilla.org/en-US/docs/Learn_web_development/Core/Scripting/What_is_JavaScript'),
      ),
    ],
  },
  {
    title: '[Demo] Advanced TypeScript Patterns',
    subtitle: 'Generics, conditional types and API-safe design',
    description:
      'Go beyond annotations and use the type system to make illegal states unrepresentable. The course covers '
      + 'generics, conditional and mapped types, and how to model API responses so mistakes fail at compile time.',
    requirements: 'Comfortable with JavaScript and basic TypeScript (interfaces, unions, modules).',
    level: 'ADVANCED',
    category: 'Programming',
    owner: 'demo_instructor1',
    publish: true,
    thumbnailUrl: thumbnail('typescript'),
    sections: [
      section('Generics in depth', 'Reusable code that stays type safe.',
        video('Constraints and defaults', 'Limit what a type parameter accepts.'),
        doc('Handbook: generics', 'Official reference with examples.',
          'https://www.typescriptlang.org/docs/handbook/2/generics.html'),
        text('When not to use a generic', 'Avoid abstraction without a second caller.',
          'A type parameter should relate two positions, such as an input and an output. If it appears only once, '
          + 'a plain type is clearer and gives better error messages.'),
      ),
      section('Conditional and mapped types', 'Compute types from other types.',
        video('Distributive conditional types', 'How unions flow through a conditional.', CLIP_TRAILER),
        doc('Handbook: conditional types', 'Official reference.',
          'https://www.typescriptlang.org/docs/handbook/2/conditional-types.html'),
        slides('Type-level patterns', 'Slides collecting the patterns used in the lectures.',
          'https://www.w3.org/Consortium/Offices/Presentations/'),
        text('Keeping type tricks readable', 'Name intermediate types.',
          'Break a complex type into named steps. Each step can be hovered in the editor, which turns a '
          + 'wall of angle brackets into a sequence you can verify one line at a time.'),
      ),
    ],
  },
];
