import re

def fix_colors():
    with open('app/src/main/java/com/example/MainActivity.kt', 'r') as f:
        content = f.read()

    # Generic background usages
    content = content.replace("Color(0xFFF9F9F9)", "MaterialTheme.colorScheme.surfaceVariant")
    content = content.replace("Color(0xFFF2F2F7)", "MaterialTheme.colorScheme.background")
    content = content.replace("Color(0xFFF4F4F5)", "MaterialTheme.colorScheme.surfaceVariant")
    content = content.replace("Color(0xFFE5E5EA)", "MaterialTheme.colorScheme.outlineVariant")
    content = content.replace("Color(0xFFE4E4E7)", "MaterialTheme.colorScheme.outlineVariant")
    content = content.replace("Color(0xFF1C1C1E)", "MaterialTheme.colorScheme.onSurface")

    # Replace containerColor = Color.White -> containerColor = MaterialTheme.colorScheme.surface
    content = re.sub(r'containerColor\s*=\s*Color\.White', 'containerColor = MaterialTheme.colorScheme.surface', content)
    # background(Color.White -> background(MaterialTheme.colorScheme.surface
    content = content.replace("background(Color.White", "background(MaterialTheme.colorScheme.surface")
    
    # Text colors
    content = re.sub(r'color\s*=\s*Color\.Black', 'color = MaterialTheme.colorScheme.onSurface', content)
    # tint = Color.Black
    content = re.sub(r'tint\s*=\s*Color\.Black', 'tint = MaterialTheme.colorScheme.onSurface', content)
    # border(1.dp, Color.Black
    content = re.sub(r'border\((\d+\.?\d*\.?d?p?),\s*Color\.Black', r'border(\1, MaterialTheme.colorScheme.onSurface', content)

    # Some OutlinedTextField explicit colors
    content = re.sub(r'focusedTextColor\s*=\s*Color\.Black', 'focusedTextColor = MaterialTheme.colorScheme.onSurface', content)
    content = re.sub(r'unfocusedTextColor\s*=\s*Color\.Black', 'unfocusedTextColor = MaterialTheme.colorScheme.onSurface', content)
    content = re.sub(r'focusedBorderColor\s*=\s*Color\.Black', 'focusedBorderColor = MaterialTheme.colorScheme.onSurface', content)
    
    # We should preserve Button text as White if container is Black? We replaced `containerColor = Color.Black`? No, we didn't replace `containerColor = Color.Black`.
    # So if a button is black, it will remain black. But we replaced `color = Color.Black` with `onSurface`. Wait, if the container is Black (which is `#000000`), the text inside is White (`Color.White`). We didn't replace `color = Color.White`! So text inside black buttons remains white.
    
    # However, if there are instances of containerColor = Color.White and text color = Color.Black, they become surface / onSurface. So it works perfectly!
    
    with open('app/src/main/java/com/example/MainActivity.kt', 'w') as f:
        f.write(content)

if __name__ == "__main__":
    fix_colors()
