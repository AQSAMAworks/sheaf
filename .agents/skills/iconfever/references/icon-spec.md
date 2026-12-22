# Contrato de direção

Mantenha `icon-spec.json` perto dos assets do projeto. Use JSON válido com valores concretos; omita campos irrelevantes. O contrato permite que outra sessão continue a família sem redescobrir as decisões.

Antes de produzir, inclua `deliveryMode` (`complete` por padrão), `signature`, `referenceObservations`, os três conceitos/aplicações com arquivos planejados, a recomendação e as variantes previstas. `delivery.json`, descrito em [delivery.md](delivery.md), controla o inventário real. Não confunda alternativas, variantes, formatos e resoluções.

Exemplo ilustrativo de estrutura (as cores e a ideia não são padrões da skill):

```json
{
  "product": {"name": "Semente", "purpose": "acompanhar pequenos hábitos", "audience": "uso pessoal", "personality": ["calmo", "encorajador"]},
  "role": "app-icon",
  "evidence": [{"path": "src/styles/theme.css", "tokens": ["--brand", "--surface"]}],
  "assumptions": ["web/PWA como destino inicial"],
  "concept": {"metaphor": "broto com espaço negativo de um passo", "why": "crescimento por pequenas ações", "family": "A"},
  "references": [{"source": "skill atlas A", "use": "silhueta simples e volume suave"}],
  "palette": {
    "base": {"value": "#385C46", "source": "--brand"},
    "glyph": {"value": "#E9F3D6", "source": "derivado de --surface"},
    "accent": {"value": "#CBDC88", "source": "proposto"}
  },
  "styleLock": {
    "canvas": [1024, 1024],
    "geometry": "curvas cheias; folha assimétrica",
    "glyphWidthRatio": 0.67,
    "presentationRadiusRatio": 0.23,
    "perspective": "frontal",
    "material": "fosco suave",
    "light": "superior esquerda; baixa intensidade",
    "shadow": "curta; verde escuro; sem sombra externa no master de plataforma",
    "detailBudget": "silhueta e dois recortes; sem texto",
    "smallVariant": "sem textura, sem filtros, recortes ampliados"
  },
  "targets": ["web"],
  "variants": ["default", "small"],
  "assets": [{"file": "app-icon-master.svg", "format": "svg", "source": "vector", "variant": "default"}],
  "validation": {"structure": "pending", "visual": "pending", "nativeSizes": [32, 64], "notes": []}
}
```

Para uma família, acrescente `items` com nome, função e metáfora de cada membro; mantenha `styleLock` compartilhado. Para uma atualização da marca, registre a mudança de direção para que assets antigos e novos não sejam misturados por acidente.

Em `referenceObservations`, registre ID/caminho, traços observados, decisão aplicada e o que não era apropriado ao produto. Distinga “inspecionada”, “anexada à geração” e “composição autoral”. Em `signature`, descreva o que permanece no material, vetor, monocromia e versão pequena.

Em `assets`, identifique `conceptId`, `variant`, `format`, `size` quando aplicável, origem vetorial/raster e caminho real. PNG 512 e PNG 1024 não são variantes diferentes. Quando o vetor simplifica o raster, registre isso.

Registre no campo de validação o resultado observado, os tamanhos inspecionados e o que continua pendente. Não use `passed` apenas porque os arquivos foram escritos.
