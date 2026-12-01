{{- define "movie-booking.fullname" -}}
{{- if .Values.fullnameOverride -}}
{{- .Values.fullnameOverride | trunc 63 | trimSuffix "-" -}}
{{- else if contains .Chart.Name .Release.Name -}}
{{- .Release.Name | trunc 63 | trimSuffix "-" -}}
{{- else -}}
{{- printf "%s-%s" .Release.Name .Chart.Name | trunc 63 | trimSuffix "-" -}}
{{- end -}}
{{- end -}}

{{- define "movie-booking.serviceName" -}}
{{- $root := .root -}}
{{- printf "%s-%s" (include "movie-booking.fullname" $root) .name | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "movie-booking.labels" -}}
app.kubernetes.io/part-of: movie-booking
app.kubernetes.io/managed-by: {{ .Release.Service }}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version | replace "+" "_" | quote }}
{{- end -}}
