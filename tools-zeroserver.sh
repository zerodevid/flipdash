#!/system/bin/sh
# Pengambil metrik zeroserver untuk FlipDash.
# node_exporter hanya memberi penghitung kumulatif untuk CPU, jadi diambil dua kali
# lalu dibagi selisih waktu server sendiri (bukan asumsi "sleep 1 = 1 detik").
#
# Ganti alamat di bawah dengan node_exporter servermu sendiri, atau lewat argumen:
#   sh zeroserver.sh http://10.0.0.5:9100/metrics
U="${1:-http://NODE-EXPORTER-HOST:9100/metrics}"
A=$(curl -s --max-time 6 "$U") || exit 1
sleep 1
B=$(curl -s --max-time 6 "$U") || exit 1
printf '%s\n---SPLIT---\n%s\n' "$A" "$B" | awk '
/^---SPLIT---$/ { fase=1; next }
{
  if ($1 ~ /^node_cpu_seconds_total\{.*mode="idle"/) { if (fase) idleB+=$2; else { idleA+=$2; cores++ } }
  else if ($1=="node_load1") load=$2
  else if ($1=="node_memory_MemTotal_bytes") memtot=$2
  else if ($1=="node_memory_MemAvailable_bytes") memav=$2
  else if ($1=="node_time_seconds") { if (fase) tB=$2; else tA=$2 }
  else if ($1=="node_boot_time_seconds") boot=$2
  else if ($1 ~ /^node_filesystem_size_bytes\{.*mountpoint="\/"\}/) fssize=$2
  else if ($1 ~ /^node_filesystem_avail_bytes\{.*mountpoint="\/"\}/) fsavail=$2
  else if ($1 ~ /^node_hwmon_temp_celsius/) { if ($2+0>suhu) suhu=$2 }
}
END {
  dt = tB - tA
  if (dt <= 0) dt = 1
  cpu = (cores>0) ? 100*(1-((idleB-idleA)/(cores*dt))) : 0
  if (cpu<0) cpu=0; if (cpu>100) cpu=100
  printf "{\"cpuPct\":%.1f,\"cores\":%d,\"load1\":%.2f,\"loadPct\":%.1f,", cpu, cores, load, load/cores*100
  printf "\"ramPct\":%.1f,\"ramUsedGb\":%.1f,\"ramTotalGb\":%.1f,", (memtot-memav)/memtot*100, (memtot-memav)/1e9, memtot/1e9
  printf "\"diskPct\":%.1f,\"diskFreeGb\":%.1f,", (fssize-fsavail)/fssize*100, fsavail/1e9
  printf "\"uptimeSec\":%d,\"suhuC\":%.1f,\"dt\":%.2f}\n", tB-boot, suhu, dt
}'
