const fs = require('fs');
const path = require('path');
const vm = require('vm');

// Parse every <script> block and fail the build on a syntax error. Without
// this a broken script is bundled silently, the browser refuses the whole
// block, and the app ships dead — CI runs this same command, so a parse
// error now stops the deploy instead of reaching the live site.
function checkSyntax(fileName, html) {
  const scriptRegex = /<script\b[^>]*>([\s\S]*?)<\/script>/gi;
  let m;
  let index = 0;
  while ((m = scriptRegex.exec(html)) !== null) {
    index++;
    const code = m[1];
    if (!code.trim()) continue;
    try {
      new vm.Script(code, { filename: `${fileName} (script #${index})` });
    } catch (err) {
      console.error(`\n❌ Syntax error in ${fileName}, script block #${index}:`);
      console.error(`   ${err.message}`);
      const line = (err.stack.match(/script #\d+\):(\d+)/) || [])[1];
      if (line) {
        const src = code.split('\n');
        const n = Number(line);
        for (let i = Math.max(0, n - 2); i < Math.min(src.length, n + 1); i++) {
          console.error(`   ${i + 1 === n ? '>' : ' '} ${src[i]}`);
        }
      }
      process.exit(1);
    }
  }
}

function compile() {
  const rootDir = __dirname;
  let indexHtml = fs.readFileSync(path.join(rootDir, 'index.html'), 'utf8');

  // Regex to match <?!= include('FileName'); ?>
  const includeRegex = /<\?!= include\('([^']+)'\);\s*\?>/g;

  let match;
  while ((match = includeRegex.exec(indexHtml)) !== null) {
    const macro = match[0];
    const fileName = match[1];
    
    // Find the file (either .html or .js or similar)
    let filePath = path.join(rootDir, `${fileName}.html`);
    if (!fs.existsSync(filePath)) {
      filePath = path.join(rootDir, `${fileName}.js`);
    }
    
    if (!fs.existsSync(filePath)) {
      console.error(`Error: File ${fileName} not found!`);
      process.exit(1);
    }
    
    const fileContent = fs.readFileSync(filePath, 'utf8');
    checkSyntax(path.basename(filePath), fileContent);

    // Wrap it in appropriate tags if it doesn't have them
    let replacement = fileContent;
    const trimmed = fileContent.trim();
    if (!trimmed.startsWith('<')) {
      if (fileName.toLowerCase().includes('style')) {
        replacement = `<style>\n${fileContent}\n</style>`;
      } else if (fileName.toLowerCase().includes('script')) {
        replacement = `<script>\n${fileContent}\n</script>`;
      }
    }
    
    // Replacer function, NOT a replacement string: with a string, sequences
    // like $& and $1 are substitution patterns, so any source file containing
    // "$&" (e.g. a regex-escape helper) would splice the include macro back
    // into the output and this loop would never terminate.
    indexHtml = indexHtml.replace(macro, () => replacement);
    // Reset regex index because we modified the string length
    includeRegex.lastIndex = 0;
  }

  // Create dist directory if it doesn't exist
  const distDir = path.join(rootDir, 'dist');
  if (!fs.existsSync(distDir)) {
    fs.mkdirSync(distDir);
  }

  fs.writeFileSync(path.join(distDir, 'index.html'), indexHtml, 'utf8');

  // Static assets (PWA manifest, app icons) live in public/ and are copied
  // verbatim — gh-pages only ever receives the contents of dist/.
  const publicDir = path.join(rootDir, 'public');
  if (fs.existsSync(publicDir)) {
    let copied = 0;
    const copyDir = (from, to) => {
      fs.mkdirSync(to, { recursive: true });
      for (const entry of fs.readdirSync(from, { withFileTypes: true })) {
        const src = path.join(from, entry.name);
        const dest = path.join(to, entry.name);
        if (entry.isDirectory()) copyDir(src, dest);
        else { fs.copyFileSync(src, dest); copied++; }
      }
    };
    copyDir(publicDir, distDir);
    console.log(`   copied ${copied} static file(s) from public/`);
  }

  // Card pictures for the wallet stack: public/cards/<brand id>.<png|jpg|webp>.
  // The app reads this index instead of probing for files that may not exist.
  const cardsDir = path.join(rootDir, 'public', 'cards');
  const cardIndex = {};
  if (fs.existsSync(cardsDir)) {
    for (const f of fs.readdirSync(cardsDir)) {
      const m = f.match(/^([a-z0-9-]+)\.(png|jpe?g|webp)$/i);
      if (m) cardIndex[m[1].toLowerCase()] = f;
    }
  }
  fs.mkdirSync(path.join(distDir, 'cards'), { recursive: true });
  fs.writeFileSync(path.join(distDir, 'cards', 'index.json'), JSON.stringify(cardIndex));
  if (Object.keys(cardIndex).length) console.log(`   card pictures: ${Object.keys(cardIndex).join(', ')}`);

  copyVendor(rootDir, distDir);

  console.log('✅ App compiled successfully to dist/index.html');
}

// Libraries and fonts ship inside the app (dist/vendor) instead of coming
// from CDNs: the Android app then starts offline-ready and never waits on a
// slow CDN before Supabase, the charts or the icons exist. Versions are
// pinned by package-lock.json (`npm ci` before building).
function copyVendor(rootDir, distDir) {
  const nm = path.join(rootDir, 'node_modules');
  const out = path.join(distDir, 'vendor');
  const scripts = {
    'supabase.js': '@supabase/supabase-js/dist/umd/supabase.js',
    'apexcharts.min.js': 'apexcharts/dist/apexcharts.min.js',
    'lucide.min.js': 'lucide/dist/umd/lucide.min.js',
  };
  fs.mkdirSync(out, { recursive: true });
  for (const [name, rel] of Object.entries(scripts)) {
    const src = path.join(nm, rel);
    if (!fs.existsSync(src)) {
      console.error(`Error: ${rel} missing — run "npm ci" first.`);
      process.exit(1);
    }
    fs.copyFileSync(src, path.join(out, name));
  }

  // Fonts: take fontsource's CSS, copy only the files it references,
  // and give the families the plain names the stylesheet uses.
  const fonts = [
    { out: 'bricolage.css', family: ['Bricolage Grotesque Variable', 'Bricolage Grotesque'],
      css: ['@fontsource-variable/bricolage-grotesque/opsz.css'] },
    { out: 'jakarta.css', family: null,
      css: [400, 500, 600, 700, 800].map((w) => `@fontsource/plus-jakarta-sans/${w}.css`) },
  ];
  const fontDir = path.join(out, 'fonts');
  fs.mkdirSync(path.join(fontDir, 'files'), { recursive: true });
  for (const f of fonts) {
    let css = '';
    for (const rel of f.css) {
      const cssPath = path.join(nm, rel);
      let text = fs.readFileSync(cssPath, 'utf8');
      // Indonesian needs Latin only; drop Cyrillic/Vietnamese/etc. subsets.
      text = text.split(/(?=\/\* )/).filter((block) => /-latin-(ext-)?/.test(block.split('\n')[0])).join('');
      text = text.replace(/url\(\.\/files\/([^)]+)\)/g, (m, file) => {
        const src = path.join(path.dirname(cssPath), 'files', file);
        if (file.endsWith('.woff2') && fs.existsSync(src)) fs.copyFileSync(src, path.join(fontDir, 'files', file));
        return `url(./files/${file})`;
      });
      css += text;
    }
    if (f.family) css = css.split(`'${f.family[0]}'`).join(`'${f.family[1]}'`);
    // woff fallbacks are not copied; every supported WebView reads woff2.
    css = css.replace(/, url\(\.\/files\/[^)]+\.woff\) format\('woff'\)/g, '');
    fs.writeFileSync(path.join(fontDir, f.out), css, 'utf8');
  }
  console.log('   bundled vendor scripts and fonts into dist/vendor');
}

compile();
