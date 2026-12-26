package com.naryzach.tailpulse.ui

/** The commands that install the agent on a computer. The app shows them for copying. */
object AgentSetup {
    const val DEFAULT_PORT = 9190

    private const val AGENT = "https://raw.githubusercontent.com/naryzach/TailPulse/main/agent/pulse_agent.py"

    fun runOnWindows(port: Int = DEFAULT_PORT): String {
        val setting = if (port == DEFAULT_PORT) "" else "\$env:PULSE_PORT=$port; "
        return "irm $AGENT -OutFile pulse_agent.py; ${setting}python pulse_agent.py"
    }

    fun allowOnWindows(port: Int = DEFAULT_PORT): String =
        "New-NetFirewallRule -DisplayName \"TailPulse Agent\" -Direction Inbound -LocalPort $port -Protocol TCP -Action Allow"

    fun runOnUnix(port: Int = DEFAULT_PORT): String {
        val setting = if (port == DEFAULT_PORT) "" else "PULSE_PORT=$port "
        return "curl -fO $AGENT && ${setting}python3 pulse_agent.py"
    }
}
