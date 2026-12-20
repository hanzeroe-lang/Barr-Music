const fs = require('fs');
const path = require('path');

const root = 'C:\\Projects\\DolbyMusic';
const excludedDirs = ['build', '.git'];

function walk(dir) {
  let results = [];
  const entries = fs.readdirSync(dir, { withFileTypes: true });
  for (const entry of entries) {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      if (!excludedDirs.some(d => fullPath.includes(d))) {
        results = results.concat(walk(fullPath));
      }
    } else {
      results.push(fullPath);
    }
  }
  return results;
}

const files = walk(root).filter(f => {
  const rel = path.relative(root, f);
  return f.endsWith('.kt') || f.endsWith('.xml') || f.endsWith('.md');
});

let changed = 0;
for (const file of files) {
  let content = fs.readFileSync(file, 'utf8');
  let old = content;
  // Replace "Dolby Music" with "BarrMusic" 
  content = content.replace(/Dolby Music/g, 'BarrMusic');
  // Also replace any encoded variants
  content = content.replace(/Dolby\s+Music/g, 'BarrMusic');
  if (content !== old) {
    fs.writeFileSync(file, content, 'utf8');
    changed++;
    console.log('Changed: ' + path.relative(root, file));
  }
}
console.log('Total files changed: ' + changed);