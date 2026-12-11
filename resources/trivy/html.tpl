{{- /*
  Trivy HTML report template (shared library resource)
  ------------------------------------------------------
  - HTML + external CSS (trivy-report.css), no JavaScript, no inline styles: works inside Jenkins' sandboxed HTML Publisher.
  - Severity filter chips are CSS-only (radio buttons + :checked selectors).
  - trivy-report.css must sit next to the generated HTML file.
  - Usage: trivy image --format template --template "@html.tpl" -o report.html <image>
*/ -}}
{{- $crit := 0 }}{{- $high := 0 }}{{- $med := 0 }}{{- $low := 0 }}{{- $unk := 0 }}
{{- $fixable := 0 }}{{- $misconf := 0 }}{{- $secrets := 0 }}
{{- range . }}
  {{- range .Vulnerabilities }}
    {{- if eq .Severity "CRITICAL" }}{{ $crit = add $crit 1 }}
    {{- else if eq .Severity "HIGH" }}{{ $high = add $high 1 }}
    {{- else if eq .Severity "MEDIUM" }}{{ $med = add $med 1 }}
    {{- else if eq .Severity "LOW" }}{{ $low = add $low 1 }}
    {{- else }}{{ $unk = add $unk 1 }}{{ end }}
    {{- if .FixedVersion }}{{ $fixable = add $fixable 1 }}{{ end }}
  {{- end }}
  {{- range .Misconfigurations }}{{ if ne .Status "PASS" }}{{ $misconf = add $misconf 1 }}{{ end }}{{ end }}
  {{- range .Secrets }}{{ $secrets = add $secrets 1 }}{{ end }}
{{- end }}
{{- $total := add $crit $high $med $low $unk }}
{{- $artifact := "unknown artifact" }}{{ if . }}{{ $artifact = (index . 0).Target }}{{ end }}
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Trivy Report · {{ escapeXML $artifact }}</title>
<link rel="stylesheet" href="trivy-report.css">
</head>
<body>
<input class="flt" type="radio" name="f" id="f-all" checked>
<input class="flt" type="radio" name="f" id="f-crit">
<input class="flt" type="radio" name="f" id="f-high">
<input class="flt" type="radio" name="f" id="f-med">
<input class="flt" type="radio" name="f" id="f-low">
<input class="flt" type="radio" name="f" id="f-fix">
<div class="wrap">

<header>
  <div class="brand">
    <div class="logo">T</div>
    <div>
      <h1>Container Security Report</h1>
      <div class="sub mono">{{ escapeXML $artifact }}</div>
    </div>
  </div>
  <div class="meta">
    Generated <b>{{ now | date "2006-01-02 15:04:05 MST" }}</b><br>
    Scanner <b>Trivy</b> · {{ len . }} target{{ if ne (len .) 1 }}s{{ end }} scanned
  </div>
</header>

{{- if gt $crit 0 }}
<div class="verdict fail"><span class="dot"></span><div><strong>Action required</strong><br>
  <span class="sub">{{ $crit }} critical vulnerabilit{{ if eq $crit 1 }}y{{ else }}ies{{ end }} found. {{ $fixable }} of {{ $total }} findings have a fix available — upgrade the affected packages or base image.</span></div></div>
{{- else if gt $total 0 }}
<div class="verdict warn"><span class="dot"></span><div><strong>Review recommended</strong><br>
  <span class="sub">No critical issues, but {{ $total }} vulnerabilit{{ if eq $total 1 }}y{{ else }}ies{{ end }} found ({{ $fixable }} fixable).</span></div></div>
{{- else }}
<div class="verdict pass"><span class="dot"></span><div><strong>No vulnerabilities found</strong><br>
  <span class="sub">The image passed the scan for the configured severities.</span></div></div>
{{- end }}

<div class="cards">
  <div class="card tot"><div class="n">{{ $total }}</div><div class="l">Total findings</div></div>
  <div class="card crit"><div class="n">{{ $crit }}</div><div class="l">Critical</div></div>
  <div class="card high"><div class="n">{{ $high }}</div><div class="l">High</div></div>
  <div class="card med"><div class="n">{{ $med }}</div><div class="l">Medium</div></div>
  <div class="card low"><div class="n">{{ $low }}</div><div class="l">Low</div></div>
  <div class="card fix"><div class="n">{{ $fixable }}</div><div class="l">Fix available</div></div>
  {{- if gt $misconf 0 }}<div class="card med"><div class="n">{{ $misconf }}</div><div class="l">Misconfigurations</div></div>{{ end }}
  {{- if gt $secrets 0 }}<div class="card crit"><div class="n">{{ $secrets }}</div><div class="l">Secrets</div></div>{{ end }}
</div>

{{- if gt $total 0 }}
<div class="dist">
  <div class="title"><span>Severity distribution</span><span>{{ div (mul $fixable 100) $total }}% fixable</span></div>
  <div class="bar">
    {{- if $crit }}<span class="bg-crit w-{{ max 1 (div (mul $crit 100) $total) }}" title="Critical: {{ $crit }}"></span>{{ end }}
    {{- if $high }}<span class="bg-high w-{{ max 1 (div (mul $high 100) $total) }}" title="High: {{ $high }}"></span>{{ end }}
    {{- if $med }}<span class="bg-med w-{{ max 1 (div (mul $med 100) $total) }}" title="Medium: {{ $med }}"></span>{{ end }}
    {{- if $low }}<span class="bg-low w-{{ max 1 (div (mul $low 100) $total) }}" title="Low: {{ $low }}"></span>{{ end }}
    {{- if $unk }}<span class="bg-unk w-{{ max 1 (div (mul $unk 100) $total) }}" title="Unknown: {{ $unk }}"></span>{{ end }}
  </div>
  <div class="legend">
    <span><i class="bg-crit"></i>Critical {{ $crit }}</span>
    <span><i class="bg-high"></i>High {{ $high }}</span>
    <span><i class="bg-med"></i>Medium {{ $med }}</span>
    <span><i class="bg-low"></i>Low {{ $low }}</span>
    {{- if $unk }}<span><i class="bg-unk"></i>Unknown {{ $unk }}</span>{{ end }}
  </div>
</div>

<div class="filters">
  <span class="lbl">Filter</span>
  <label class="chip" for="f-all">All ({{ $total }})</label>
  {{- if $crit }}<label class="chip" for="f-crit">Critical ({{ $crit }})</label>{{ end }}
  {{- if $high }}<label class="chip" for="f-high">High ({{ $high }})</label>{{ end }}
  {{- if $med }}<label class="chip" for="f-med">Medium ({{ $med }})</label>{{ end }}
  {{- if $low }}<label class="chip" for="f-low">Low ({{ $low }})</label>{{ end }}
  <label class="chip" for="f-fix">Fixable only ({{ $fixable }})</label>
</div>
{{- end }}

{{- range . }}
{{- $tc := 0 }}{{ $th := 0 }}{{ $tm := 0 }}{{ $tl := 0 }}
{{- range .Vulnerabilities }}
  {{- if eq .Severity "CRITICAL" }}{{ $tc = add $tc 1 }}{{ else if eq .Severity "HIGH" }}{{ $th = add $th 1 }}{{ else if eq .Severity "MEDIUM" }}{{ $tm = add $tm 1 }}{{ else if eq .Severity "LOW" }}{{ $tl = add $tl 1 }}{{ end }}
{{- end }}
<details class="target" open>
  <summary>
    <span class="tname mono">{{ escapeXML .Target }}</span>
    <span class="ttype">{{ .Class }}{{ if .Type }} · {{ .Type }}{{ end }}</span>
    <span class="pills">
      {{- if or .Vulnerabilities .Misconfigurations .Secrets }}
        {{- if $tc }}<span class="pill c">{{ $tc }} C</span>{{ end }}
        {{- if $th }}<span class="pill h">{{ $th }} H</span>{{ end }}
        {{- if $tm }}<span class="pill m">{{ $tm }} M</span>{{ end }}
        {{- if $tl }}<span class="pill l">{{ $tl }} L</span>{{ end }}
      {{- else }}<span class="pill ok">✓ clean</span>{{ end }}
    </span>
  </summary>

  {{- if .Vulnerabilities }}
  <table class="tbl">
    <thead><tr>
      <th>Severity</th><th>Vulnerability</th><th>Package</th><th>Installed → Fixed</th><th>Details</th><th>Published</th>
    </tr></thead>
    <tbody>
    {{- range .Vulnerabilities }}
      {{- $score := 0.0 }}
      {{- range $src, $c := .CVSS }}{{ if gt $c.V3Score $score }}{{ $score = $c.V3Score }}{{ end }}{{ end }}
      <tr class="v s-{{ .Severity }}{{ if .FixedVersion }} fixable{{ end }}">
        <td>
          <span class="sev {{ .Severity }}">{{ .Severity }}</span>
          {{- if gt $score 0.0 }}<br><span class="score">CVSS <b>{{ printf "%.1f" $score }}</b></span>{{ end }}
        </td>
        <td class="mono">
          {{- if .PrimaryURL }}<a href="{{ .PrimaryURL }}" target="_blank" rel="noopener">{{ .VulnerabilityID }}</a>
          {{- else }}{{ .VulnerabilityID }}{{ end }}
        </td>
        <td>
          <span class="pkg mono">{{ escapeXML .PkgName }}</span>
          {{- if .PkgPath }}<span class="path">{{ escapeXML .PkgPath }}</span>{{ end }}
        </td>
        <td class="mono nowrap">
          <span class="ver-old">{{ escapeXML .InstalledVersion }}</span>
          {{- if .FixedVersion }}<span class="arrow">→</span><span class="ver-new">{{ escapeXML .FixedVersion }}</span>
          {{- else }}<span class="arrow">→</span><span class="nofix">no fix yet</span>{{ end }}
        </td>
        <td>
          <div class="vtitle">{{ if .Title }}{{ escapeXML .Title }}{{ else }}{{ .VulnerabilityID }}{{ end }}</div>
          {{- if .Description }}<div class="desc">{{ escapeXML .Description }}</div>{{ end }}
          {{- if .References }}
          <details class="more"><summary>References ({{ len .References }})</summary>
            <ul class="refs">{{ range .References }}<li><a href="{{ . }}" target="_blank" rel="noopener">{{ escapeXML . }}</a></li>{{ end }}</ul>
          </details>
          {{- end }}
        </td>
        <td class="date">{{ with .PublishedDate }}{{ .Format "2006-01-02" }}{{ else }}—{{ end }}</td>
      </tr>
    {{- end }}
    </tbody>
  </table>
  {{- end }}

  {{- if .Misconfigurations }}
  <div class="section-h">Misconfigurations</div>
  <table class="tbl">
    <thead><tr><th>Severity</th><th>ID</th><th>Title</th><th>Message / Resolution</th></tr></thead>
    <tbody>
    {{- range .Misconfigurations }}{{ if ne .Status "PASS" }}
      <tr class="v s-{{ .Severity }}">
        <td><span class="sev {{ .Severity }}">{{ .Severity }}</span></td>
        <td class="mono">{{ if .PrimaryURL }}<a href="{{ .PrimaryURL }}" target="_blank" rel="noopener">{{ .ID }}</a>{{ else }}{{ .ID }}{{ end }}</td>
        <td>{{ escapeXML .Title }}</td>
        <td>{{ escapeXML .Message }}{{ if .Resolution }}<div class="desc">{{ escapeXML .Resolution }}</div>{{ end }}</td>
      </tr>
    {{- end }}{{ end }}
    </tbody>
  </table>
  {{- end }}

  {{- if .Secrets }}
  <div class="section-h">Secrets</div>
  <table class="tbl">
    <thead><tr><th>Severity</th><th>Rule</th><th>Title</th><th>Location</th></tr></thead>
    <tbody>
    {{- range .Secrets }}
      <tr class="v s-{{ .Severity }}">
        <td><span class="sev {{ .Severity }}">{{ .Severity }}</span></td>
        <td class="mono">{{ escapeXML .RuleID }}</td>
        <td>{{ escapeXML .Title }}</td>
        <td class="mono">lines {{ .StartLine }}–{{ .EndLine }}</td>
      </tr>
    {{- end }}
    </tbody>
  </table>
  {{- end }}

  {{- if not (or .Vulnerabilities .Misconfigurations .Secrets) }}
  <div class="empty">✓ No issues detected in this target</div>
  {{- end }}
</details>
{{- else }}
<div class="verdict pass"><span class="dot"></span><div><strong>Nothing to report</strong><br><span class="sub">Trivy returned no scan targets.</span></div></div>
{{- end }}

<footer>Generated by Trivy · Build report template from the shared Jenkins library</footer>
</div>
</body>
</html>
