import { tokenStore } from './tokenStore';

/** Public user fields returned by the Spring Boot API. */
export interface AppUser {
  id: string;
  email: string;
  display_name: string | null;
  role: 'USER' | 'ADMIN';
  created_at: string;
}

/** Authorization-code values collected by the client. */
export interface AuthCodeInput {
  code: string;
  codeVerifier: string;
  redirectUri: string;
}

/** Our app JWT and public account profile, shared by both providers. */
export interface AppLoginResult {
  token: string;
  user: AppUser;
}

// Preserve existing GitHub imports.
export type GitHubLoginInput = AuthCodeInput;
export type GitHubLoginResult = AppLoginResult;

/** An API failure with its HTTP status available to the UI. */
export class ApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

/** Handles endpoint. */
function endpoint(path: string): string {
  const baseUrl = process.env.EXPO_PUBLIC_API_URL?.trim();

  if (!baseUrl) {
    throw new Error('EXPO_PUBLIC_API_URL is not configured.');
  }

  return `${baseUrl.replace(/\/+$/, '')}${path}`;
}

/** Handles error Message. */
function errorMessage(body: unknown, status: number): string {
  if (typeof body === 'object' && body !== null) {
    const problem = body as { detail?: unknown; title?: unknown };

    if (typeof problem.detail === 'string' && problem.detail.trim()) {
      return problem.detail;
    }

    if (typeof problem.title === 'string' && problem.title.trim()) {
      return problem.title;
    }
  }

  return `Request failed (HTTP ${status}).`;
}

/** Handles request. */
async function request<T>(
  path: string,
  options: RequestInit,
  authenticated: boolean,
): Promise<T> {
  const url = endpoint(path);
  const headers = new Headers(options.headers);
  headers.set('Accept', 'application/json');

  if (authenticated) {
    const token = await tokenStore.get();

    if (!token) {
      throw new ApiError(401, 'Sign in to continue.');
    }

    headers.set('Authorization', `Bearer ${token}`);
  }

  let response: Response;

  try {
    response = await fetch(url, {
      ...options,
      headers,
      credentials: 'omit',
    });
  } catch (error) {
    if (options.signal?.aborted) {
      throw error;
    }
    throw new Error(
      'Could not reach the API. Check your connection and try again.',
    );
  }

  let body: unknown;

  try {
    body = await response.json();
  } catch (error) {
    if (options.signal?.aborted) throw error;
    if (response.ok && response.status !== 204) {
      throw new ApiError(502, 'The API returned an invalid JSON response.');
    }
  }

  if (!response.ok) {
    throw new ApiError(response.status, errorMessage(body, response.status));
  }

  return body as T;
}

/** Exchanges the provider code without attaching an existing app JWT. */
export function exchangeGitHubCode(
  input: GitHubLoginInput,
): Promise<GitHubLoginResult> {
  return request<GitHubLoginResult>(
    '/auth/github',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(input),
    },
    false,
  );
}

/** Exchanges a Google code without attaching an existing app JWT. */
export function exchangeGoogleCode(
  input: AuthCodeInput,
): Promise<AppLoginResult> {
  return request<AppLoginResult>(
    '/auth/google',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        code: input.code,
        code_verifier: input.codeVerifier,
        redirect_uri: input.redirectUri,
      }),
    },
    false,
  );
}

/** Verifies a native Google ID token without attaching an existing app JWT. */
export function exchangeGoogleIdToken(idToken: string): Promise<AppLoginResult> {
  return request<AppLoginResult>('/auth/google', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ idToken }),
  }, false);
}

/** Loads the current account using the stored app JWT. */
export function getMe(): Promise<AppUser> {
  return request<AppUser>('/me', { method: 'GET' }, true);
}

/** Catalog fields shared by public browsing and the admin directory. */
export interface CatalogPart {
  part_id: string;
  category: string;
  name: string;
  price: number | null;
  created_at: string;
}

/** One catalog specification used by a compatibility rule. */
export interface CompatibilitySpecification {
  label: string;
  value: string;
}

/** Full public catalog detail for the part information dialog. */
export interface CatalogPartDetail extends CatalogPart {
  /**
   * Optional while a deployed API is being upgraded. Older API versions return
   * the base catalog part without the compatibility-detail fields.
   */
  specification_verified?: boolean;
  compatibility_specifications?: CompatibilitySpecification[];
}

/** Global non-null price bounds for the catalog slider. */
export interface CatalogPriceRange {
  min_price: number | null;
  max_price: number | null;
}

/** A bounded database page using the OpenAPI pagination contract. */
export interface DirectoryPage<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

/** Summary fields returned for one of the signed-in user's saved builds. */
export interface SavedBuild {
  build_id: string;
  user_id: string;
  name: string;
  budget: number | null;
  total_price: number | null;
  created_at: string;
}

/** Normalizes saved-build summaries returned with either snake_case or camelCase fields. */
function normalizeSavedBuild(value: unknown): SavedBuild {
  if (typeof value !== 'object' || value === null) {
    throw new ApiError(502, 'The API returned an invalid saved build.');
  }

  const fields = value as Record<string, unknown>;
  const buildId = fields.build_id ?? fields.buildId;
  const userId = fields.user_id ?? fields.userId;
  const createdAt = fields.created_at ?? fields.createdAt;
  const totalPrice = fields.total_price ?? fields.totalPrice;
  const budget = fields.budget;
  const numberOrNull = (field: unknown): number | null => {
    if (field === null || field === undefined) return null;
    const parsed = typeof field === 'number' ? field : Number(field);
    return Number.isFinite(parsed) ? parsed : null;
  };

  if (typeof buildId !== 'string' || typeof userId !== 'string'
    || typeof fields.name !== 'string' || typeof createdAt !== 'string') {
    throw new ApiError(502, 'The API returned an incomplete saved build.');
  }

  return {
    build_id: buildId,
    user_id: userId,
    name: fields.name,
    budget: numberOrNull(budget),
    total_price: numberOrNull(totalPrice),
    created_at: createdAt,
  };
}

/** A saved build detail, including its current selected parts. */
export interface SavedBuildDetail {
  id: string;
  name: string;
  budget: number | null;
  parts: Array<CatalogPart & { quantity: number }>;
  createdAt: string;
}

/** Fields saved when finalizing a new build or updating an existing one. */
export interface SavedBuildInput {
  name: string;
  budget: number | null;
  parts: Array<{ partId: string; quantity: number }>;
}

/** Parameters shared by both read-only directories. */
export interface DirectoryRequest {
  q: string;
  page: number;
  size?: number;
  signal?: AbortSignal;
}

/** Optional category filter accepted by the public catalog route. */
export interface CatalogRequest extends DirectoryRequest {
  category?: string;
  minPrice?: number;
  maxPrice?: number;
  // CPU
  minCores?: number;
  maxTdp?: number;
  microarchitecture?: string;
  // Motherboard
  socket?: string;
  formFactor?: string;
  minMemorySlots?: number;
  // Video Card
  chipset?: string;
  minMemory?: number;
  maxLength?: number;
  // Power Supply
  minWattage?: number;
  efficiency?: string;
  modular?: string;
  // Case
  caseType?: string;
  color?: string;
}

/** Encodes search terms so literal punctuation cannot become URL parameters. */
function directoryPath(path: string, { q, page, size = 10 }: DirectoryRequest): string {
  return `${path}?${new URLSearchParams({ q: q.trim(), page: String(page), size: String(size) })}`;
}

/** Loads private account data with the app bearer token and no HTTP cache. */
export function getAdminUsers(input: DirectoryRequest): Promise<DirectoryPage<AppUser>> {
  return request(directoryPath('/admin/users', input), { method: 'GET', cache: 'no-store', signal: input.signal }, true);
}

/** Searches the public catalog without attaching private account credentials. */
export function getCatalogParts(input: CatalogRequest): Promise<DirectoryPage<CatalogPart>> {
  const params = new URLSearchParams({
    q: input.q.trim(),
    page: String(input.page),
    size: String(input.size ?? 10),
  });
  if (input.category) params.set('category', input.category);
  if (input.minPrice !== undefined) params.set('minPrice', String(input.minPrice));
  if (input.maxPrice !== undefined) params.set('maxPrice', String(input.maxPrice));

  // CPU filters
  if (input.minCores !== undefined) params.set('minCores', String(input.minCores));
  if (input.maxTdp !== undefined) params.set('maxTdp', String(input.maxTdp));
  if (input.microarchitecture?.trim()) params.set('microarchitecture', input.microarchitecture.trim());

  // Motherboard filters
  if (input.socket?.trim()) params.set('socket', input.socket.trim());
  if (input.formFactor?.trim()) params.set('formFactor', input.formFactor.trim());
  if (input.minMemorySlots !== undefined) params.set('minMemorySlots', String(input.minMemorySlots));

  // Video card filters
  if (input.chipset?.trim()) params.set('chipset', input.chipset.trim());
  if (input.minMemory !== undefined) params.set('minMemory', String(input.minMemory));
  if (input.maxLength !== undefined) params.set('maxLength', String(input.maxLength));

  // Power supply filters
  if (input.minWattage !== undefined) params.set('minWattage', String(input.minWattage));
  if (input.efficiency?.trim()) params.set('efficiency', input.efficiency.trim());
  if (input.modular?.trim()) params.set('modular', input.modular.trim());

  // Case filters
  if (input.caseType?.trim()) params.set('caseType', input.caseType.trim());
  if (input.color?.trim()) params.set('color', input.color.trim());
  return request(`/parts?${params.toString()}`, { method: 'GET', signal: input.signal }, false);
}

/** Loads the catalog-wide minimum and maximum listed prices. */
export function getCatalogPriceRange(): Promise<CatalogPriceRange> {
  return request('/parts/price-range', { method: 'GET' }, false);
}

/** Loads a part and the catalog values used by compatibility rules. */
export function getCatalogPart(id: string): Promise<CatalogPartDetail> {
  return request(`/parts/${encodeURIComponent(id)}`, { method: 'GET' }, false);
}

/** Loads the current user's paginated builds, optionally filtered by name. */
export function getSavedBuilds(input: DirectoryRequest): Promise<DirectoryPage<SavedBuild>> {
  return request<DirectoryPage<unknown>>(directoryPath('/builds', input), { method: 'GET', signal: input.signal }, true)
    .then((page) => ({ ...page, content: page.content.map(normalizeSavedBuild) }));
}

/** Loads a saved build's selected parts before opening it for editing. */
export function getSavedBuild(id: string): Promise<SavedBuildDetail> {
  return request(`/builds/${encodeURIComponent(id)}`, { method: 'GET' }, true);
}

/** Creates a named saved build for the signed-in user. */
export function createSavedBuild(input: SavedBuildInput): Promise<SavedBuildDetail> {
  return request('/builds', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(input) }, true);
}

/** Patches budget-only changes when a saved baseline is available; otherwise replaces the full build. */
export function updateSavedBuild(id: string, input: SavedBuildInput, previous?: SavedBuildDetail): Promise<SavedBuildDetail> {
  if (previous?.id === id && previous.name === input.name && previous.budget !== input.budget
      && previous.parts.length === input.parts.length
      && previous.parts.every(part => input.parts.some(selection => selection.partId === part.part_id && selection.quantity === part.quantity))) {
    return updateSavedBuildBudget(id, input.budget);
  }
  return request(`/builds/${encodeURIComponent(id)}`, { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(input) }, true);
}

/** Changes only an owned saved build's budget; null removes the spending limit. */
export function updateSavedBuildBudget(id: string, budget: number | null): Promise<SavedBuildDetail> {
  return request(`/builds/${encodeURIComponent(id)}`, { method: 'PATCH', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ budget }) }, true);
}

/** Admin user fields may be edited without granting access to change account roles. */
export interface UpdateAdminUserInput {
  email: string;
  displayName: string | null;
}

/** Editable catalog fields used for creating and updating a part. */
export interface AdminPartInput {
  category: string;
  name: string;
  price: number | null;
}

/** Updates an account's email and display name. The server retains the current role. */
export function updateAdminUser(id: string, input: UpdateAdminUserInput): Promise<AppUser> {
  return request(`/admin/users/${encodeURIComponent(id)}`, {
    method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(input),
  }, true);
}

/** Deletes an account by its public identifier. */
export function deleteAdminUser(id: string): Promise<void> {
  return request(`/admin/users/${encodeURIComponent(id)}`, { method: 'DELETE' }, true);
}

/** Creates a catalog part. */
export function createAdminPart(input: AdminPartInput): Promise<CatalogPart> {
  return request('/parts', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(input) }, true);
}

/** Updates editable catalog fields. */
export function updateAdminPart(id: string, input: AdminPartInput): Promise<CatalogPart> {
  return request(`/parts/${encodeURIComponent(id)}`, {
    method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(input),
  }, true);
}

/** Deletes a catalog part by its public identifier. */
export function deleteAdminPart(id: string): Promise<void> {
  return request(`/parts/${encodeURIComponent(id)}`, { method: 'DELETE' }, true);
}

/** Updates the signed-in user's profile display name. */
export function updateProfile(displayName: string): Promise<AppUser> {
  return request<AppUser>(
    '/me',
    {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ displayName }),
    },
    true,
  );
}

/** Deletes the signed-in user's account. */
export function deleteAccount(): Promise<void> {
  return request<void>('/me', { method: 'DELETE' }, true);
}

/** Summary of a public community build with aggregate rating info. */
export interface CommunityBuild {
  build_id: string;
  user_id: string;
  author_display_name: string | null;
  name: string;
  budget: number | null;
  total_price: number;
  average_rating: number | null;
  review_count: number;
  created_at: string;
}

/** A single user review and 1-10 rating for a PC build. */
export interface BuildReview {
  id: string;
  build_id: string;
  user_id: string;
  author_display_name: string | null;
  rating: number;
  comment: string;
  created_at: string;
}

/** Payload for posting a new build review. */
export interface CreateBuildReviewInput {
  rating: number;
  comment: string;
}

/** Parameters for paginated review lists. */
export interface ReviewListRequest {
  page: number;
  size?: number;
  signal?: AbortSignal;
}

/** Lists community builds, optionally filtered by build name or author display name. */
export function getCommunityBuilds(input: DirectoryRequest,): Promise<DirectoryPage<CommunityBuild>> {
  return request<DirectoryPage<CommunityBuild>>(
      directoryPath('/builds/community', input),
      { method: 'GET', signal: input.signal },
      true,
  );
}

/** Lists paginated reviews for a specific PC build. */
export function getBuildReviews(
    buildId: string,
    input: ReviewListRequest,
): Promise<DirectoryPage<BuildReview>> {
  const params = new URLSearchParams({
    page: String(input.page),
    size: String(input.size ?? 10),
  });
  return request<DirectoryPage<BuildReview>>(
      `/builds/${encodeURIComponent(buildId)}/reviews?${params.toString()}`,
      { method: 'GET', signal: input.signal },
      true,
  );
}

/** Creates a 1-10 rating and comment on a PC build. */
export function createBuildReview(
    buildId: string,
    input: CreateBuildReviewInput,
): Promise<BuildReview> {
  return request<BuildReview>(
      `/builds/${encodeURIComponent(buildId)}/reviews`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(input),
      },
      true,
  );
}

/** Deletes a review. */
export function deleteBuildReview(
    buildId: string,
    reviewId: string,
): Promise<void> {
  return request<void>(
      `/builds/${encodeURIComponent(buildId)}/reviews/${encodeURIComponent(reviewId)}`,
      { method: 'DELETE' },
      true,
  );
}
/** Server-evaluated evidence for one selection rule. */
export interface CompatibilityCheck {
  outcome: 'COMPATIBLE' | 'INCOMPATIBLE' | 'UNKNOWN';
  impact: 'HARD_CONFLICT' | 'RECOMMENDATION';
  basis: string;
  code: string;
  message: string;
  part_ids: string[];
  compared_specifications: { part_id: string; specification: string; value: string }[];
  missing_specifications: { part_id: string; specification: string }[];
  suggested_parts: { part_id: string; name: string; category: string; satisfies_requirement: string }[];
}

/** Existing compatibility contract shared by saved builds and draft previews. */
export interface BuildCompatibility {
  status: 'GREEN' | 'YELLOW' | 'RED';
  summary: string;
  compatible: boolean;
  checks: CompatibilityCheck[];
  facts: { part_id: string; label: string; value: string }[];
}

/** Evaluates current parts without persisting the draft. */
export function previewCompatibility(parts: { partId: string; quantity: number }[], signal?: AbortSignal): Promise<BuildCompatibility> {
  return request('/builds/compatibility/preview', {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ parts }), signal,
  }, true);
}
