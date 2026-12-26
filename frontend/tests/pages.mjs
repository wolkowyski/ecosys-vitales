// Opens every page and tab with every role, on a computer and on a phone. It fails if a page has an error, asks for
// something that does not answer, has something out of the screen, or a text that is hard to read. The app has to be
// running with the demo data.   node tests/pages.mjs [address] [folder for pictures]
import { mkdirSync, readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { chromium } from 'playwright'

const [address = 'http://localhost:8080', pictures] = process.argv.slice(2)
const AXE = readFileSync(createRequire(import.meta.url).resolve('axe-core/axe.min.js'), 'utf8')
const RULES = ['color-contrast', 'button-name', 'link-name', 'label', 'image-alt']
const SCREENS = [{ width: 1280, height: 800 }, { width: 390, height: 844 }]

const ALL = ['/', '/agenda#Actividades', '/chat', '/avisos', '/mi-cuenta']
const PERSON = '/residentes/2'
const CARE = [PERSON, `${PERSON}#Ficha médica`, `${PERSON}#Cuidados`, `${PERSON}#Alimentación`, `${PERSON}#Turnos`]
const PAGES = {
  gerente: [...ALL, '/residentes', '/residentes#Lista de espera', ...CARE, `${PERSON}#Cuotas`, '/aprobaciones', '/agenda', '/cocina', '/alimentacion', '/inventario', '/inventario#Movimientos', '/pedidos', '/cuotas', '/informes', '/usuarios', '/auditoria'],
  jefa: [...ALL, '/residentes', ...CARE, '/aprobaciones', '/agenda', '/cocina', '/alimentacion', '/inventario', '/inventario#Movimientos', '/pedidos'],
  enfermera: [...ALL, '/residentes', '/residentes/nuevo', ...CARE, '/agenda', '/cocina', '/inventario', '/inventario#Movimientos'],
  cocina: [...ALL, '/cocina', '/alimentacion', '/inventario', '/inventario#Movimientos', '/pedidos'],
  cocinero: ['/', '/cocina', '/alimentacion', '/inventario'],
  recepcion: [...ALL, '/residentes', '/residentes/nuevo', PERSON, `${PERSON}#Alimentación`, `${PERSON}#Turnos`, `${PERSON}#Cuotas`, '/agenda', '/cuotas'],
  administracion: [...ALL, '/residentes', '/residentes/nuevo', PERSON, `${PERSON}#Alimentación`, `${PERSON}#Cuotas`, '/inventario', '/pedidos', '/cuotas', '/informes', '/usuarios', '/auditoria'],
}

if (pictures) mkdirSync(pictures, { recursive: true })
const browser = await chromium.launch()
const problems = new Set()
let opened = 0

/** Runs in the page: what is past the edge of the screen and cannot be reached by scrolling its box. */
function outside() {
  const scrolls = (e) => /auto|scroll/.test(getComputedStyle(e).overflowX) && e.scrollWidth > e.clientWidth
  const unreachable = (e) => {
    for (let p = e.parentElement; p && p.tagName !== 'MAIN'; p = p.parentElement) if (scrolls(p)) return false
    return true
  }
  const cut = [...document.querySelectorAll('main :is(button, input, a, td, th)')].filter((e) => {
    const box = e.getBoundingClientRect()
    return box.width > 0 && box.right > innerWidth + 2 && unreachable(e)
  })
  return { extra: document.documentElement.scrollWidth - innerWidth, cut: cut.length }
}

async function visit(user, routes, viewport) {
  const answer = await fetch(`${address}/api/auth/login`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ username: user, password: 'vitales' }),
  })
  const { accessToken } = await answer.json()
  const context = await browser.newContext({ viewport, locale: 'es-AR', timezoneId: 'America/Argentina/Buenos_Aires', reducedMotion: 'reduce' })
  await context.addInitScript((token) => localStorage.setItem('vitales.token', token), accessToken)
  const page = await context.newPage()
  let where = ''
  const note = (problem) => problems.add(`${viewport.width} ${user} ${where}: ${problem}`)
  page.on('console', (m) => m.type() === 'error' && note(m.text().slice(0, 160)))
  page.on('pageerror', (e) => note(e.message.slice(0, 160)))
  page.on('response', (r) => r.status() >= 400 && note(`${r.status()} ${r.url()}`))
  for (where of routes) {
    const [route, tab] = where.split('#')
    await page.goto(address + route, { waitUntil: 'networkidle' })
    if (tab) {
      await page.getByRole('tab', { name: tab, exact: true }).click()
      await page.waitForLoadState('networkidle')
    }
    await page.locator('main h1').waitFor()
    const { extra, cut } = await page.evaluate(outside)
    if (extra > 1 || cut) note(`${extra} px wider than the screen, ${cut} things out of reach`)
    await page.evaluate(AXE) // not a script tag: the content policy of the app would stop it, as it should
    const { violations } = await page.evaluate((rules) => window.axe.run(document, { runOnly: rules }), RULES)
    for (const v of violations) for (const n of v.nodes) note(`${v.id} ${n.any[0]?.data?.contrastRatio ?? ''} ${n.html.slice(0, 120)}`)
    if (pictures) {
      const name = where.normalize('NFD').replace(/[^\w/#-]/g, '').replace(/[/#]+/g, '_')
      await page.screenshot({ path: `${pictures}/${viewport.width}-${user}${name}.png`, fullPage: true })
    }
    opened++
  }
  await context.close()
}

await Promise.all(SCREENS.flatMap((viewport) => Object.entries(PAGES).map(([user, routes]) => visit(user, routes, viewport))))
await browser.close()
for (const problem of problems) console.log(problem)
console.log(`${opened} pages opened, ${problems.size} problems`)
process.exit(problems.size ? 1 : 0)
