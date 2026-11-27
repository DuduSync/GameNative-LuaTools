# GameNative + LuaTools

Fork do [GameNative](https://github.com/utkarshdalal/GameNative) v1.4.1 com o pipeline de manifestos do **LuaTools** portado nativamente, mais um catálogo de jogos e um gerenciador.

Instala ao lado do GameNative oficial — o app id continua `app.gamenative`, então **não dá para ter os dois instalados**. Se você já tem o oficial, desinstale antes (ou compile com um `applicationId` diferente).

## O que adiciona

### Catálogo com busca na Steam
Configurações → LuaTools → **Abrir catálogo**

- **Buscar**: digita o nome do jogo, o AppID vem da própria loja (sem digitar número), e o botão Adicionar já dispara o download.
- **Adicionados**: lista o que veio de manifesto, com tamanho em disco, status de instalação e uma lixeira que apaga arquivos, licença sintética, manifestos em cache e chaves de depot.

### Pipeline de manifestos
Adiciona jogos que a conta **não possui**, a partir de fontes da comunidade:

```
fonte (Hubcap) → zip com <appid>.lua + <depot>_<gid>.manifest
    ↓
LuaManifestParser: addappid(depot, 1, "chave") + setManifestid(depot, "gid", size)
    ↓
chave AES vai para LuaDepotKeyProvider; .manifest para .DepotDownloader/target/
    ↓
licença sintética + entrada SteamApp → aparece na biblioteca
    ↓
libgndownload.so lê o manifesto do disco (manifest_on_disk) e baixa do CDN
```

### Instalar Fix
Menu do jogo → **Instalar Fix**: fixes da comunidade (Ryuu, LuaTools generic/online, Perondepot, Unsteam) com `WINEDLLOVERRIDES` reaplicado a cada launch.

## Fontes

| Fonte | Estado | Observação |
|---|---|---|
| **Hubcap** | funciona | entrega o zip completo com os `.manifest`. Precisa de API key (25 manifestos/dia) |
| Steamtools.games | parcial | só `.lua` + `key.vdf`, **sem `.manifest`** — não basta sozinho |
| Ryuu | instável | precisa de sessão/auth key |
| TwentyTwo Cloud | morta | HTTP 521 |
| Sushi | morta | repo removido do GitHub |

O gerenciamento de fontes está em Configurações → LuaTools, com key por fonte.

## Limitações conhecidas

- **Jogos com .NET/XNA puro não rodam** (ex.: Stardew Valley) — o CLR não existe no Wine, o instalador roda e falha em silêncio.
- O download usa o CDN da Steam, que responde 401 sem *manifest request code*. É por isso que o `.manifest` em disco é obrigatório: sem ele, o depot é descartado.
- Sem `steam_bootstrap.c`/lógica equivalente de ticket de posse — o Unchained original tem isso num `.so` fechado. Jogos que exigem ticket podem falhar no launch mesmo com fix aplicado.

## Build

Requisitos: Android SDK 36, NDK 27.3, JDK 21, Python 3.

```bash
git clone --recurse-submodules https://github.com/DuduSync/<repo>.git
cd <repo>
echo "sdk.dir=/caminho/do/sdk" > local.properties
./gradlew :app:assembleModernDebug
```

APK em `app/build/outputs/apk/modern/debug/`.

### Rust (`libgndownload.so`)

O motor de download é Rust e **o `.so` compilado é versionado** em `app/src/main/jniLibs/arm64-v8a/` (o Gradle não compila Rust).

```bash
cd app/src/main/cpp/gn-download/rust
rustup target add aarch64-linux-android
export ANDROID_NDK_HOME=/caminho/do/ndk/27.3.13750724
export PATH="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH"
export CC_aarch64_linux_android=aarch64-linux-android26-clang
export AR_aarch64_linux_android=llvm-ar
cargo build --release --target aarch64-linux-android
cp target/aarch64-linux-android/release/libgndownload.so \
   ../../jniLibs/arm64-v8a/libgndownload.so
```

**Verifique sempre:**

```bash
readelf -d libgndownload.so | grep NEEDED
```

Tem que listar `libc.so`. Sem isso, a libc foi linkada estaticamente e o app morre com SIGSEGV em `getauxval`.

### Build no Termux (aarch64)

O SDK oficial só traz `aapt2`/`cmake` para x86_64. É preciso:

1. **AAPT2 aarch64** compilado do fonte (`arriRgb31/aapt2-termux`) + protobuf compilado localmente (o pacote do Termux está com ABI de absl quebrada).
2. `-Pandroid.aapt2FromMavenOverride=/caminho/aapt2` no Gradle.
3. Wrapper de linker para o Rust apontando o `-L` para o sysroot do NDK (nunca a glibc do Termux).

## Créditos e licença

Fork de [GameNative](https://github.com/utkarshdalal/GameNative) (GPL-3.0). O pipeline de manifestos foi estudado a partir do [Unchained](https://github.com/Kaal31/Unchained) e do formato do [LuaTools](https://github.com/madoiscool/LuaTools).

Licença: **GPL-3.0** (herdada do GameNative).

## Aviso

Software para rodar jogos. Você é responsável por como usa e por cumprir as leis e os termos de serviço que se aplicam a você. Sem garantias.
