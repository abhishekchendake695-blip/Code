package com.example.data.remote

enum class AiProvider(val id: String, val label: String, val subtitle: String) {
    GROQ("GROQ", "Groq", "Ultra-fast LPU inference (Llama 4, Qwen 3, DeepSeek, Mixtral)"),
    CLAUDE("CLAUDE", "Claude", "Anthropic Claude 4 & 3.7 Sonnet/Opus for Claude Code"),
    OPENAI_CODEX("OPENAI_CODEX", "Codex", "OpenAI Codex CLI, o3, o4-mini & GPT-4.1 coding models"),
    GEMINI("GEMINI", "Gemini", "Google multimodal & reasoning (requires Firebase AI Logic)"),
    CUSTOM_API("CUSTOM_API", "Custom API", "OpenAI-compatible / Remote Docker Agent HTTP bridge")
}

data class AiModelInfo(
    val id: String,
    val displayName: String,
    val provider: AiProvider,
    val badge: String,
    val contextWindow: String,
    val description: String,
    val isFromLiveDiscovery: Boolean = false
)

data class CliAgentTool(
    val id: String,
    val name: String,
    val runtime: String,
    val installCommand: String,
    val runCommand: String,
    val envVar: String,
    val description: String
)

data class RuntimeToolchain(
    val id: String,
    val name: String,
    val packageManager: String,
    val dockerImage: String,
    val checkCommand: String,
    val initCommand: String,
    val testCommand: String,
    val description: String
)

object CliAndRuntimeCatalog {
    val codingCliAgents: List<CliAgentTool> = listOf(
        CliAgentTool(
            id = "claude_code",
            name = "Claude Code CLI",
            runtime = "npm (Node.js 18+)",
            installCommand = "npm install -g @anthropic-ai/claude-code",
            runCommand = "claude -p \"Review repo and fix failing tests\"",
            envVar = "ANTHROPIC_API_KEY",
            description = "Agentic terminal coding assistant by Anthropic for multi-file edits, tests, and Git commits."
        ),
        CliAgentTool(
            id = "openai_codex",
            name = "OpenAI Codex CLI",
            runtime = "npm (Node.js 22+)",
            installCommand = "npm install -g @openai/codex",
            runCommand = "codex \"Refactor API routes and add unit tests\"",
            envVar = "OPENAI_API_KEY",
            description = "Lightweight open-source terminal coding agent powered by OpenAI Codex & o-series models."
        ),
        CliAgentTool(
            id = "gemini_cli",
            name = "Gemini CLI",
            runtime = "npm (Node.js 20+)",
            installCommand = "npm install -g @google/gemini-cli",
            runCommand = "gemini -p \"Summarize architecture and open issues\"",
            envVar = "GEMINI_API_KEY (CLI) / Firebase (App)",
            description = "Open-source terminal AI agent for repository Q&A, shell workflows, and MCP tools."
        ),
        CliAgentTool(
            id = "aider_cli",
            name = "Aider (Python 3)",
            runtime = "Python 3 + pip/pipx",
            installCommand = "python3 -m pip install -U aider-chat",
            runCommand = "aider --model groq/llama-3.3-70b-versatile",
            envVar = "GROQ_API_KEY / ANTHROPIC_API_KEY",
            description = "Git-aware Python 3 pair programmer supporting Groq, Claude, OpenAI, and local models."
        ),
        CliAgentTool(
            id = "goose_cli",
            name = "Goose Developer Agent",
            runtime = "CLI / pipx / Homebrew",
            installCommand = "pip3 install goose-ai",
            runCommand = "goose session start",
            envVar = "OPENAI_API_KEY / ANTHROPIC_API_KEY",
            description = "Extensible developer agent for automated builds, shell scripts, and MCP integrations."
        ),
        CliAgentTool(
            id = "opencode_cli",
            name = "OpenCode CLI",
            runtime = "npm / Go binary",
            installCommand = "npm install -g opencode-ai",
            runCommand = "opencode",
            envVar = "GROQ_API_KEY / OPENAI_API_KEY",
            description = "Terminal coding assistant supporting Groq, Anthropic, OpenAI, and local providers."
        )
    )

    val runtimes: List<RuntimeToolchain> = listOf(
        RuntimeToolchain(
            id = "nodejs_npm",
            name = "Node.js + npm / npx",
            packageManager = "npm / pnpm / bun",
            dockerImage = "node:22-alpine",
            checkCommand = "node -v && npm -v",
            initCommand = "npm init -y && npm install typescript tsx --save-dev",
            testCommand = "npm test && npm run lint",
            description = "JavaScript & TypeScript runtime required by Claude Code, Codex CLI, Next.js, and Vite."
        ),
        RuntimeToolchain(
            id = "python3",
            name = "Python 3 + pip / uv",
            packageManager = "pip3 / uv / poetry",
            dockerImage = "python:3.12-slim",
            checkCommand = "python3 --version && pip3 --version",
            initCommand = "python3 -m venv .venv && source .venv/bin/activate && pip3 install fastapi uvicorn pytest",
            testCommand = "python3 -m pytest -q",
            description = "Core Python 3 ecosystem for FastAPI backends, AI scripts, Aider, and ML pipelines."
        ),
        RuntimeToolchain(
            id = "golang",
            name = "Go Toolchain",
            packageManager = "go modules",
            dockerImage = "golang:1.23-alpine",
            checkCommand = "go version",
            initCommand = "go mod init example.com/service && go mod tidy",
            testCommand = "go test ./...",
            description = "Compiled static binaries for fast microservices, CLI tools, and SSH/Docker agents."
        ),
        RuntimeToolchain(
            id = "rust_cargo",
            name = "Rust + Cargo",
            packageManager = "cargo / rustup",
            dockerImage = "rust:1.83-slim",
            checkCommand = "rustc --version && cargo --version",
            initCommand = "cargo init --bin my-agent",
            testCommand = "cargo test && cargo clippy",
            description = "Memory-safe systems runtime for high-throughput servers and native CLI binaries."
        ),
        RuntimeToolchain(
            id = "flutter_dart",
            name = "Flutter 3 + Dart",
            packageManager = "pub (flutter pub)",
            dockerImage = "ghcr.io/cirruslabs/flutter:stable",
            checkCommand = "flutter --version && dart --version",
            initCommand = "flutter create app && cd app && flutter pub get",
            testCommand = "flutter analyze && flutter test",
            description = "Cross-platform Android, iOS, and Web UI framework with hot reload."
        ),
        RuntimeToolchain(
            id = "android_kotlin",
            name = "Kotlin + Gradle (Android)",
            packageManager = "Gradle Version Catalog",
            dockerImage = "ghcr.io/codepocket/android-sdk36:latest",
            checkCommand = "java -version && gradle --version",
            initCommand = "gradle tasks --all",
            testCommand = "gradle :app:testDebugUnitTest :app:assembleDebug",
            description = "Native Android Jetpack Compose & Kotlin Coroutines build toolchain."
        ),
        RuntimeToolchain(
            id = "docker_compose",
            name = "Docker + Compose",
            packageManager = "docker buildx / compose",
            dockerImage = "docker:27-dind",
            checkCommand = "docker --version && docker compose version",
            initCommand = "docker compose up -d --build",
            testCommand = "docker ps --format 'table {{.Names}}\\t{{.Status}}'",
            description = "Isolated container sandboxes for running remote coding CLIs safely."
        )
    )
}

object ModelCatalog {
    val claudeModels: List<AiModelInfo> = listOf(
        AiModelInfo(
            id = "claude-sonnet-4-20250514",
            displayName = "Claude Sonnet 4",
            provider = AiProvider.CLAUDE,
            badge = "Claude Code",
            contextWindow = "200K ctx",
            description = "Primary balanced model powering Claude Code multi-file engineering."
        ),
        AiModelInfo(
            id = "claude-opus-4-20250514",
            displayName = "Claude Opus 4",
            provider = AiProvider.CLAUDE,
            badge = "Flagship",
            contextWindow = "200K ctx",
            description = "Deepest architectural reasoning, complex debugging & refactors."
        ),
        AiModelInfo(
            id = "claude-3-7-sonnet-latest",
            displayName = "Claude 3.7 Sonnet",
            provider = AiProvider.CLAUDE,
            badge = "Hybrid",
            contextWindow = "200K ctx",
            description = "Extended thinking coding and step-by-step verification."
        ),
        AiModelInfo(
            id = "claude-3-5-haiku-latest",
            displayName = "Claude 3.5 Haiku",
            provider = AiProvider.CLAUDE,
            badge = "Fast",
            contextWindow = "200K ctx",
            description = "Rapid CLI command synthesis, commit messages & quick edits."
        )
    )

    val codexModels: List<AiModelInfo> = listOf(
        AiModelInfo(
            id = "codex-mini-latest",
            displayName = "Codex Mini",
            provider = AiProvider.OPENAI_CODEX,
            badge = "Codex CLI",
            contextWindow = "200K ctx",
            description = "Purpose-built reasoning model optimized for OpenAI Codex CLI."
        ),
        AiModelInfo(
            id = "gpt-4.1",
            displayName = "GPT-4.1",
            provider = AiProvider.OPENAI_CODEX,
            badge = "1M ctx",
            contextWindow = "1M ctx",
            description = "High-precision instruction following & long-context coding."
        ),
        AiModelInfo(
            id = "gpt-4.1-mini",
            displayName = "GPT-4.1 Mini",
            provider = AiProvider.OPENAI_CODEX,
            badge = "Fast",
            contextWindow = "1M ctx",
            description = "Cost-effective coding assistant with full 1M context window."
        ),
        AiModelInfo(
            id = "o4-mini",
            displayName = "OpenAI o4-mini",
            provider = AiProvider.OPENAI_CODEX,
            badge = "Reasoning",
            contextWindow = "200K ctx",
            description = "Fast STEM and algorithmic reasoning for shell & test debugging."
        ),
        AiModelInfo(
            id = "o3",
            displayName = "OpenAI o3",
            provider = AiProvider.OPENAI_CODEX,
            badge = "Deep Think",
            contextWindow = "200K ctx",
            description = "Frontier multi-step software architecture and root-cause analysis."
        )
    )

    val geminiModels: List<AiModelInfo> = listOf(
        AiModelInfo(
            id = "gemini-3.8-flash",
            displayName = "Gemini 3.8 Flash",
            provider = AiProvider.GEMINI,
            badge = "Default",
            contextWindow = "1M ctx",
            description = "Balanced frontier-class coding & multimodal model."
        ),
        AiModelInfo(
            id = "gemini-4-argon",
            displayName = "Gemini 4 Argon",
            provider = AiProvider.GEMINI,
            badge = "Reasoning",
            contextWindow = "2M ctx",
            description = "Deep architecture, complex debugging & STEM reasoning."
        ),
        AiModelInfo(
            id = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite",
            provider = AiProvider.GEMINI,
            badge = "Ultra Fast",
            contextWindow = "1M ctx",
            description = "Low-latency boilerplate, diffs & quick CLI explanations."
        ),
        AiModelInfo(
            id = "gemini-nano-banana-2.1",
            displayName = "Gemini Nano Banana 2.1",
            provider = AiProvider.GEMINI,
            badge = "Image Gen",
            contextWindow = "Multimodal",
            description = "UI asset & diagram image generation and editing."
        ),
        AiModelInfo(
            id = "gemini-3-pro-image",
            displayName = "Gemini 3 Pro Image",
            provider = AiProvider.GEMINI,
            badge = "Pro Image",
            contextWindow = "Multimodal",
            description = "High-fidelity architecture diagrams & UI mockups."
        ),
        AiModelInfo(
            id = "gemini-3.1-flash-lite-image",
            displayName = "Gemini 3.1 Flash-Lite Image",
            provider = AiProvider.GEMINI,
            badge = "Fast Image",
            contextWindow = "Multimodal",
            description = "Fast low-latency visual asset generation."
        ),
        AiModelInfo(
            id = "gemini-3.1-flash-tts-preview",
            displayName = "Gemini 3.1 Flash TTS",
            provider = AiProvider.GEMINI,
            badge = "Audio TTS",
            contextWindow = "Speech",
            description = "Low-latency spoken code walkthroughs."
        )
    )

    val defaultGroqModels: List<AiModelInfo> = listOf(
        AiModelInfo(
            id = "llama-3.3-70b-versatile",
            displayName = "Llama 3.3 70B Versatile",
            provider = AiProvider.GROQ,
            badge = "Flagship",
            contextWindow = "128K ctx",
            description = "High-accuracy code generation, refactoring & planning."
        ),
        AiModelInfo(
            id = "llama-3.1-8b-instant",
            displayName = "Llama 3.1 8B Instant",
            provider = AiProvider.GROQ,
            badge = "Instant",
            contextWindow = "128K ctx",
            description = "Sub-second shell commands, git messages & unit snippets."
        ),
        AiModelInfo(
            id = "meta-llama/llama-4-scout-17b-16e-instruct",
            displayName = "Llama 4 Scout 17B",
            provider = AiProvider.GROQ,
            badge = "Llama 4",
            contextWindow = "128K ctx",
            description = "Fast MoE instruction & code review model."
        ),
        AiModelInfo(
            id = "meta-llama/llama-4-maverick-17b-128e-instruct",
            displayName = "Llama 4 Maverick 17B",
            provider = AiProvider.GROQ,
            badge = "Llama 4 MoE",
            contextWindow = "128K ctx",
            description = "128-expert mixture model for multi-file reasoning."
        ),
        AiModelInfo(
            id = "qwen/qwen3-32b",
            displayName = "Qwen 3 32B",
            provider = AiProvider.GROQ,
            badge = "Coding",
            contextWindow = "128K ctx",
            description = "Strong multilingual & algorithmic code synthesis."
        ),
        AiModelInfo(
            id = "deepseek-r1-distill-llama-70b",
            displayName = "DeepSeek R1 Distill 70B",
            provider = AiProvider.GROQ,
            badge = "Reasoning",
            contextWindow = "128K ctx",
            description = "Chain-of-thought debugging & systems architecture."
        ),
        AiModelInfo(
            id = "openai/gpt-oss-120b",
            displayName = "GPT-OSS 120B",
            provider = AiProvider.GROQ,
            badge = "120B",
            contextWindow = "128K ctx",
            description = "Large open-weight reasoning and code synthesis."
        ),
        AiModelInfo(
            id = "openai/gpt-oss-20b",
            displayName = "GPT-OSS 20B",
            provider = AiProvider.GROQ,
            badge = "Fast 20B",
            contextWindow = "128K ctx",
            description = "Low-latency open-weight coding assistant."
        ),
        AiModelInfo(
            id = "moonshotai/kimi-k2-instruct",
            displayName = "Kimi K2 Instruct",
            provider = AiProvider.GROQ,
            badge = "Agentic",
            contextWindow = "128K ctx",
            description = "Long-horizon tool use and repository planning."
        ),
        AiModelInfo(
            id = "gemma2-9b-it",
            displayName = "Gemma 2 9B IT",
            provider = AiProvider.GROQ,
            badge = "Compact",
            contextWindow = "8K ctx",
            description = "Lightweight instruction tuning for quick lookups."
        ),
        AiModelInfo(
            id = "mixtral-8x7b-32768",
            displayName = "Mixtral 8x7B",
            provider = AiProvider.GROQ,
            badge = "MoE",
            contextWindow = "32K ctx",
            description = "Classic sparse MoE model for general coding."
        ),
        AiModelInfo(
            id = "whisper-large-v3-turbo",
            displayName = "Whisper Large V3 Turbo",
            provider = AiProvider.GROQ,
            badge = "Voice STT",
            contextWindow = "Audio",
            description = "Ultra-fast speech-to-text model on Groq."
        )
    )

    fun findModel(providerId: String, modelId: String, extraGroqModels: List<AiModelInfo> = emptyList()): AiModelInfo {
        val all = claudeModels + codexModels + geminiModels + defaultGroqModels + extraGroqModels
        return all.firstOrNull { it.provider.id == providerId && it.id == modelId }
            ?: AiModelInfo(
                id = modelId,
                displayName = modelId,
                provider = AiProvider.entries.firstOrNull { it.id == providerId } ?: AiProvider.CUSTOM_API,
                badge = "Custom",
                contextWindow = "API",
                description = "Configured model endpoint."
            )
    }
}
