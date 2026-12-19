/** Feature flag controlling whether the frontend uses the backend REST API (default: false). */
export const isApiModeEnabled = (): boolean =>
  typeof import.meta !== 'undefined' && import.meta.env?.VITE_API_MODE === 'true'
