import io

path = 'app/src/main/java/dev/orbit/launcher/ui/settings/SettingsComponents.kt'
with io.open(path, encoding='utf-8') as fh:
    lines = fh.read().split('\n')

start = None
for i, line in enumerate(lines):
    if 'private fun OptionRowLegacy(' in line:
        start = i
        break
assert start is not None, 'legacy fn not found'

end = None
for j in range(start, len(lines)):
    if lines[j].startswith('/** Small source badge'):
        end = j
        break
assert end is not None, 'anchor not found'

begin = start
for k in range(start - 1, start - 4, -1):
    if lines[k].strip().startswith('/**'):
        begin = k
        break

del lines[begin:end]
text = '\n'.join(lines)

text = text.replace(
    "import androidx.compose.foundation.layout.height\nimport androidx.compose.foundation.layout.padding",
    "import androidx.compose.foundation.layout.height\nimport androidx.compose.foundation.layout.heightIn\nimport androidx.compose.foundation.layout.padding",
)
text = text.replace(
    "import androidx.compose.ui.text.font.FontWeight\nimport androidx.compose.ui.unit.dp",
    "import androidx.compose.ui.text.font.FontWeight\nimport androidx.compose.ui.text.style.TextAlign\nimport androidx.compose.ui.text.style.TextOverflow\nimport androidx.compose.ui.unit.dp",
)
text = text.replace(
    "import dev.orbit.launcher.ui.theme.OrbitColors\nimport dev.orbit.launcher.ui.theme.OrbitThemeTokens",
    "import dev.orbit.launcher.ui.theme.OrbitColors\nimport dev.orbit.launcher.ui.theme.OrbitPalette\nimport dev.orbit.launcher.ui.theme.OrbitThemeTokens",
)

with io.open(path, 'w', encoding='utf-8') as fh:
    fh.write(text)
print('trimmed legacy fn')
