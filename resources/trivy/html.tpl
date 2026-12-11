{{- /*
  Trivy HTML report template (shared library resource)
  ------------------------------------------------------
  - Pure HTML + CSS, no JavaScript: works inside Jenkins' sandboxed HTML Publisher.
  - Severity filter chips are CSS-only (radio buttons + :checked selectors).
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
<style>
  :root{
    --bg:#0f172a; --panel:#111c33; --panel2:#16233f; --line:#24324f;
    --text:#e2e8f0; --muted:#94a3b8; --accent:#38bdf8;
    --crit:#ef4444; --high:#f97316; --med:#eab308; --low:#3b82f6; --unk:#64748b; --ok:#22c55e;
  }
  *{box-sizing:border-box}
  body{margin:0;background:var(--bg);color:var(--text);
       font:14px/1.5 -apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,Helvetica,Arial,sans-serif}
  a{color:var(--accent);text-decoration:none} a:hover{text-decoration:underline}
  code,.mono{font-family:ui-monospace,SFMono-Regular,Menlo,Consolas,monospace;font-size:12.5px}
  .wrap{max-width:1400px;margin:0 auto;padding:28px 24px 60px}

  /* ---------- header ---------- */
  header{display:flex;justify-content:space-between;align-items:flex-end;gap:16px;flex-wrap:wrap;
         padding-bottom:20px;border-bottom:1px solid var(--line);margin-bottom:24px}
  .brand{display:flex;align-items:center;gap:12px}
  .logo{width:42px;height:42px;border-radius:10px;background:linear-gradient(135deg,#38bdf8,#6366f1);
        display:flex;align-items:center;justify-content:center;font-weight:800;font-size:20px;color:#fff}
  h1{margin:0;font-size:22px;letter-spacing:.2px}
  .sub{color:var(--muted);font-size:13px}
  .meta{text-align:right;color:var(--muted);font-size:12.5px}
  .meta b{color:var(--text);font-weight:600}

  /* ---------- verdict banner ---------- */
  .verdict{display:flex;align-items:center;gap:14px;padding:16px 20px;border-radius:12px;margin-bottom:22px;
           border:1px solid var(--line);background:var(--panel)}
  .verdict .dot{width:14px;height:14px;border-radius:50%;flex:none}
  .verdict.fail{border-color:rgba(239,68,68,.45);background:linear-gradient(90deg,rgba(239,68,68,.14),var(--panel) 60%)}
  .verdict.fail .dot{background:var(--crit);box-shadow:0 0 0 5px rgba(239,68,68,.2)}
  .verdict.warn{border-color:rgba(234,179,8,.45);background:linear-gradient(90deg,rgba(234,179,8,.12),var(--panel) 60%)}
  .verdict.warn .dot{background:var(--med);box-shadow:0 0 0 5px rgba(234,179,8,.2)}
  .verdict.pass{border-color:rgba(34,197,94,.45);background:linear-gradient(90deg,rgba(34,197,94,.14),var(--panel) 60%)}
  .verdict.pass .dot{background:var(--ok);box-shadow:0 0 0 5px rgba(34,197,94,.2)}
  .verdict strong{font-size:16px}

  /* ---------- summary cards ---------- */
  .cards{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:14px;margin-bottom:18px}
  .card{background:var(--panel);border:1px solid var(--line);border-radius:12px;padding:16px 18px;position:relative;overflow:hidden}
  .card::before{content:"";position:absolute;left:0;top:0;bottom:0;width:4px;background:var(--c,var(--accent))}
  .card .n{font-size:30px;font-weight:700;line-height:1.1}
  .card .l{color:var(--muted);font-size:12px;text-transform:uppercase;letter-spacing:.8px;margin-top:4px}
  .card.crit{--c:var(--crit)} .card.crit .n{color:var(--crit)}
  .card.high{--c:var(--high)} .card.high .n{color:var(--high)}
  .card.med{--c:var(--med)}   .card.med .n{color:var(--med)}
  .card.low{--c:var(--low)}   .card.low .n{color:var(--low)}
  .card.fix{--c:var(--ok)}    .card.fix .n{color:var(--ok)}
  .card.tot{--c:var(--accent)}

  /* ---------- distribution bar ---------- */
  .dist{background:var(--panel);border:1px solid var(--line);border-radius:12px;padding:16px 18px;margin-bottom:28px}
  .dist .title{display:flex;justify-content:space-between;color:var(--muted);font-size:12px;
               text-transform:uppercase;letter-spacing:.8px;margin-bottom:10px}
  .bar{display:flex;height:14px;border-radius:7px;overflow:hidden;background:var(--panel2)}
  .bar span{display:block;height:100%}
  .legend{display:flex;gap:18px;flex-wrap:wrap;margin-top:10px;font-size:12.5px;color:var(--muted)}
  .legend i{display:inline-block;width:10px;height:10px;border-radius:2px;margin-right:6px;vertical-align:-1px}

  /* ---------- filter chips (CSS only) ---------- */
  .filters{display:flex;gap:8px;flex-wrap:wrap;align-items:center;margin:0 0 16px}
  .filters .lbl{color:var(--muted);font-size:12px;text-transform:uppercase;letter-spacing:.8px;margin-right:4px}
  .flt{position:absolute;opacity:0;pointer-events:none}
  .chip{cursor:pointer;user-select:none;padding:6px 12px;border-radius:999px;border:1px solid var(--line);
        background:var(--panel);color:var(--muted);font-size:12.5px;font-weight:600}
  .chip:hover{border-color:var(--accent);color:var(--text)}
  #f-all:checked ~ .wrap label[for=f-all],
  #f-crit:checked ~ .wrap label[for=f-crit],
  #f-high:checked ~ .wrap label[for=f-high],
  #f-med:checked ~ .wrap label[for=f-med],
  #f-low:checked ~ .wrap label[for=f-low],
  #f-fix:checked ~ .wrap label[for=f-fix]{background:var(--accent);border-color:var(--accent);color:#0b1220}
  #f-crit:checked ~ .wrap tr.v:not(.s-CRITICAL),
  #f-high:checked ~ .wrap tr.v:not(.s-HIGH),
  #f-med:checked  ~ .wrap tr.v:not(.s-MEDIUM),
  #f-low:checked  ~ .wrap tr.v:not(.s-LOW),
  #f-fix:checked  ~ .wrap tr.v:not(.fixable){display:none}

  /* ---------- target sections ---------- */
  details.target{background:var(--panel);border:1px solid var(--line);border-radius:12px;margin-bottom:16px;overflow:hidden}
  details.target > summary{list-style:none;cursor:pointer;padding:14px 18px;display:flex;align-items:center;gap:12px;flex-wrap:wrap}
  details.target > summary::-webkit-details-marker{display:none}
  details.target > summary::before{content:"▸";color:var(--muted);transition:transform .15s}
  details.target[open] > summary::before{transform:rotate(90deg)}
  details.target[open] > summary{border-bottom:1px solid var(--line);background:var(--panel2)}
  .tname{font-weight:600;word-break:break-all}
  .ttype{font-size:11px;padding:2px 8px;border-radius:6px;background:#1e293b;color:var(--muted);
         border:1px solid var(--line);text-transform:uppercase;letter-spacing:.6px}
  .pills{margin-left:auto;display:flex;gap:6px}
  .pill{font-size:11.5px;font-weight:700;padding:2px 9px;border-radius:999px;color:#fff}
  .pill.c{background:var(--crit)} .pill.h{background:var(--high)} .pill.m{background:var(--med);color:#1a1a1a}
  .pill.l{background:var(--low)} .pill.ok{background:rgba(34,197,94,.15);color:var(--ok);border:1px solid rgba(34,197,94,.4)}

  /* ---------- tables ---------- */
  .tbl{width:100%;border-collapse:collapse}
  .tbl th{position:sticky;top:0;background:#0d1730;text-align:left;font-size:11px;text-transform:uppercase;
          letter-spacing:.7px;color:var(--muted);padding:10px 14px;border-bottom:1px solid var(--line);white-space:nowrap}
  .tbl td{padding:11px 14px;border-bottom:1px solid rgba(36,50,79,.6);vertical-align:top}
  .tbl tr:last-child td{border-bottom:none}
  .tbl tr.v:hover td{background:rgba(56,189,248,.05)}
  .tbl tr.v td:first-child{border-left:3px solid transparent}
  .tbl tr.s-CRITICAL td:first-child{border-left-color:var(--crit)}
  .tbl tr.s-HIGH td:first-child{border-left-color:var(--high)}
  .tbl tr.s-MEDIUM td:first-child{border-left-color:var(--med)}
  .tbl tr.s-LOW td:first-child{border-left-color:var(--low)}

  .sev{display:inline-block;min-width:78px;text-align:center;font-size:11px;font-weight:700;
       padding:3px 8px;border-radius:6px;letter-spacing:.5px}
  .sev.CRITICAL{background:rgba(239,68,68,.16);color:#fca5a5;border:1px solid rgba(239,68,68,.5)}
  .sev.HIGH{background:rgba(249,115,22,.16);color:#fdba74;border:1px solid rgba(249,115,22,.5)}
  .sev.MEDIUM{background:rgba(234,179,8,.14);color:#fde047;border:1px solid rgba(234,179,8,.45)}
  .sev.LOW{background:rgba(59,130,246,.16);color:#93c5fd;border:1px solid rgba(59,130,246,.5)}
  .sev.UNKNOWN{background:rgba(100,116,139,.2);color:#cbd5e1;border:1px solid rgba(100,116,139,.5)}
  .score{display:inline-block;margin-top:5px;font-size:11px;color:var(--muted)}
  .score b{color:var(--text)}

  .pkg{font-weight:600}
  .path{display:block;color:var(--muted);font-size:11.5px;word-break:break-all}
  .ver-old{color:#fca5a5}
  .ver-new{color:#86efac;font-weight:600}
  .arrow{color:var(--muted);margin:0 6px}
  .nofix{color:var(--muted);font-style:italic}
  .vtitle{font-weight:500}
  .desc{color:var(--muted);font-size:12.5px;margin-top:4px;display:-webkit-box;-webkit-line-clamp:2;
        -webkit-box-orient:vertical;overflow:hidden}
  details.more summary{cursor:pointer;color:var(--accent);font-size:12px;margin-top:4px;list-style:none}
  details.more summary::-webkit-details-marker{display:none}
  .refs{margin:6px 0 0;padding-left:16px;font-size:12px;word-break:break-all}
  .date{white-space:nowrap;color:var(--muted);font-size:12.5px}

  .empty{padding:28px;text-align:center;color:var(--ok);font-weight:600}
  .section-h{font-size:13px;text-transform:uppercase;letter-spacing:.8px;color:var(--muted);
             padding:12px 18px;background:#0d1730;border-top:1px solid var(--line)}
  footer{margin-top:36px;color:var(--muted);font-size:12px;text-align:center}
  @media print{
    body{background:#fff;color:#000} .filters{display:none}
    .card,.dist,details.target,.verdict{background:#fff;border-color:#ccc}
  }
</style>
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
    {{- if $crit }}<span style="width:calc({{ $crit }} / {{ $total }} * 100%);background:var(--crit)" title="Critical: {{ $crit }}"></span>{{ end }}
    {{- if $high }}<span style="width:calc({{ $high }} / {{ $total }} * 100%);background:var(--high)" title="High: {{ $high }}"></span>{{ end }}
    {{- if $med }}<span style="width:calc({{ $med }} / {{ $total }} * 100%);background:var(--med)" title="Medium: {{ $med }}"></span>{{ end }}
    {{- if $low }}<span style="width:calc({{ $low }} / {{ $total }} * 100%);background:var(--low)" title="Low: {{ $low }}"></span>{{ end }}
    {{- if $unk }}<span style="width:calc({{ $unk }} / {{ $total }} * 100%);background:var(--unk)" title="Unknown: {{ $unk }}"></span>{{ end }}
  </div>
  <div class="legend">
    <span><i style="background:var(--crit)"></i>Critical {{ $crit }}</span>
    <span><i style="background:var(--high)"></i>High {{ $high }}</span>
    <span><i style="background:var(--med)"></i>Medium {{ $med }}</span>
    <span><i style="background:var(--low)"></i>Low {{ $low }}</span>
    {{- if $unk }}<span><i style="background:var(--unk)"></i>Unknown {{ $unk }}</span>{{ end }}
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
        <td class="mono" style="white-space:nowrap">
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
