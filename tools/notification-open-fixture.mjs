import { createServer } from 'node:http'

let fixture = { targetAccount: 'a', notificationId: 'qa-0', delayMs: 0, published: false }

function account(id, displayName) {
  return { id, username: id, acct: id, display_name: displayName }
}

function event(id, displayName, createdAt) {
  return { id, type: 'follow', created_at: createdAt, account: account(`sender-${id}`, displayName) }
}

function send(response, body, status = 200) {
  response.writeHead(status, { 'Content-Type': 'application/json' })
  response.end(JSON.stringify(body))
}

const server = createServer(async (request, response) => {
  const url = new URL(request.url, 'http://127.0.0.1')
  if (request.method === 'POST' && url.pathname === '/fixture') {
    try {
      const next = JSON.parse(await Array.fromAsync(request).then(chunks => Buffer.concat(chunks)))
      if (!['a', 'b'].includes(next.targetAccount) ||
          !/^qa-\d+$/.test(next.notificationId) ||
          !Number.isInteger(next.delayMs) || next.delayMs < 0 || next.delayMs > 3000 ||
          typeof next.published !== 'boolean') {
        send(response, {}, 400)
        return
      }
      fixture = next
      send(response, fixture)
    } catch {
      send(response, {}, 400)
    }
    return
  }
  const id = request.headers.authorization === 'Bearer fixture-b' ? 'b' : 'a'
  switch (url.pathname) {
    case '/api/v1/notifications': {
      if (url.searchParams.has('max_id')) {
        send(response, [])
        return
      }
      const { targetAccount, notificationId, delayMs, published } = fixture
      const rows = Array.from({ length: 8 }, (_, index) => {
        const number = index + 1
        return event(`old-${id}-${number}`, `Cached ${id} ${number}`, '2026-11-29T00:00:00Z')
      })
      if (published && id === targetAccount) {
        rows.unshift(event(notificationId, `Nagisa QA ${notificationId}`, '2026-11-30T00:00:00Z'))
      }
      setTimeout(() => send(response, rows), delayMs)
      return
    }
    case '/api/v1/accounts/verify_credentials':
      send(response, account(`account-${id}`, `QA ${id}`))
      return
    case '/api/v1/markers':
      send(response, { notifications: { last_read_id: `old-${id}-1` } })
      return
    case '/api/v1/timelines/home':
    case '/api/v1/announcements':
    case '/api/v1/mutes':
    case '/api/v1/blocks':
    case '/api/v1/filters':
    case '/api/v2/filters':
      send(response, [])
      return
    default:
      send(response, {}, 404)
  }
})

server.listen(10442, '127.0.0.1', () => process.stdout.write('Notification fixture ready on 127.0.0.1:10442\n'))
