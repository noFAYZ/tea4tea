// Renders store/screenshots.html to store/screenshots/1..6.png (1080×1920).
// Needs playwright-core (PLAYWRIGHT=<path to it>) and Chrome (CHROME=<path>, defaults to the Windows install).
const path = require('path')
const { chromium } = require(process.env.PLAYWRIGHT ?? 'playwright-core')
;(async () => {
  const b = await chromium.launch({ executablePath: process.env.CHROME ?? 'C:/Program Files/Google/Chrome/Application/chrome.exe' })
  const p = await b.newPage({ viewport: { width: 2400, height: 2000 } })
  await p.goto('file:///' + path.join(__dirname, 'screenshots.html').replace(/\\/g, '/'))
  await p.evaluate(() => document.fonts.ready)
  const slides = await p.$$('section.s')
  for (const [i, el] of slides.entries()) await el.screenshot({ path: path.join(__dirname, 'screenshots', `${i + 1}.png`) })
  await b.close()
  console.log('rendered', slides.length)
})()
