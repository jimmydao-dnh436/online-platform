// Small constructors that keep the demo course definitions short and the lesson payloads consistent
// with CreateLessonRequest (VIDEO needs url + duration, DOCUMENT/SLIDES need url, TEXT needs content).

// Public, stable sample clips. The duration must match the real file, because the learner's progress
// is measured against it (the backend completes a video at 90% of durationSeconds).
export const CLIP_SHORT = { url: 'https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4', seconds: 10 };
export const CLIP_TRAILER = { url: 'https://download.blender.org/durian/trailer/sintel_trailer-480p.mp4', seconds: 52 };

// picsum serves a deterministic image per seed, so thumbnails stay identical across runs.
export const thumbnail = (seed) => `https://picsum.photos/seed/la-demo-${seed}/640/360.jpg`;

export const video = (title, description, clip = CLIP_SHORT) => ({
  contentType: 'VIDEO', title, description, contentUrl: clip.url, durationSeconds: clip.seconds,
});

export const doc = (title, description, contentUrl) => ({ contentType: 'DOCUMENT', title, description, contentUrl });

export const slides = (title, description, contentUrl) => ({ contentType: 'SLIDES', title, description, contentUrl });

// Paragraphs are joined with a blank line so the reader renders them as separate blocks.
export const text = (title, description, ...paragraphs) => ({
  contentType: 'TEXT', title, description, content: paragraphs.join('\n\n'),
});

export const section = (title, description, ...lessons) => ({ title, description, lessons });
