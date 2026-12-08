export const bench = {
  canvas: '#eef2f8',
  surface: '#ffffff',
  panel: '#f7f9fc',
  ink: '#15233d',
  muted: '#475873',
  line: '#cbd6e6',
  cobalt: '#204bd4',
  cobaltTint: '#e9efff',
  navy: '#152745',
  onNavy: '#d7e4ff',
  danger: '#a32322',
  dangerTint: '#fff1ef',
  warning: '#795003',
  warningTint: '#fff5df',
  success: '#116349',
  successTint: '#e9f6ef',
  contentWidth: 1280,
  wideAt: 880,
} as const;

const categoryNames: Record<string, string> = {
  cpu: 'CPU',
  'cpu-cooler': 'CPU cooler',
  memory: 'Memory',
  'internal-hard-drive': 'Internal drive',
  'external-hard-drive': 'External drive',
  'video-card': 'Video card',
  os: 'Operating system',
  ups: 'UPS',
};

export function categoryName(category: string): string {
  return categoryNames[category] ?? category.replaceAll('-', ' ').replace(/^./, char => char.toUpperCase());
}
