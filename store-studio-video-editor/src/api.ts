export const params = new URLSearchParams(location.search)
const key = params.get('key') ?? ''
export const videoId = params.get('video') ?? ''

export class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message)
  }
}

export async function api(path: string, body?: unknown): Promise<Response> {
  const reply = await fetch('/api/' + path, {
    method: body === undefined ? 'GET' : 'POST',
    headers: { 'X-Chameleon-Key': key },
    body: body === undefined || body instanceof Blob ? body : JSON.stringify(body),
  })
  if (!reply.ok) throw new ApiError(reply.status, await reply.text())
  return reply
}

export const operation = async (name: string, args: object = {}, hash?: string) =>
  (await api('do', { name, args, hash })).json() as Promise<{ text: string; hash?: string }>

/** The same page for another video of the project. */
export const videoUrl = (id: string, page = '') => `?${new URLSearchParams({ key, video: id, ...(page && { page }) })}`
