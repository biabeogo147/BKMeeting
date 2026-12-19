"""Audit saved QDC measurements and prepare plot data without model execution."""
from pathlib import Path
import hashlib
import json
import statistics as st

root = Path(__file__).resolve().parent
repo = root.parents[1]
data = repo / 'model-engineering/build'
metrics = json.loads((data / 'qdc-benchmark/comparison/comparison.json').read_bytes())
for item in json.loads((data / 'migration-sha256.json').read_bytes()):
    if item['path'].endswith('.json'):
        assert hashlib.sha256((data / item['path']).read_bytes()).hexdigest() == item['sha256']
for model in ('zipformer', 'vpcd'):
    rows = [json.loads(p.read_bytes()) for p in sorted((data / 'qdc-device-results' / model / 'raw').glob('*.json'))]
    assert len(rows) == 6 and all(r['quality_passed'] for r in rows)
    assert len({r['device_fingerprint'] for r in rows}) == len({r['payload_manifest_checksum'] for r in rows}) == 1
    for config, control in metrics[model]['configurations'].items():
        subset = sorted((r for r in rows if r['configuration'] == config), key=lambda r:r['run_index'])
        assert len(subset) == 3 and all(r['artifact_id'] == control['artifact_id'] for r in subset)
        target = 'htp' if 'htp' in config else 'cpu'
        if target == 'htp':
            assert all(r['cpu_fallback_disabled'] and r['htp_execution_observed'] and r['strict_npu'] for r in subset)
        values = sorted(t for r in subset for t in r['latency_ms'])
        assert len(values) == 300 and all(len(r['latency_ms'])==100 for r in subset)
        actual = (st.median(values), values[284], st.pstdev(values), st.median(r['session_creation_ms'] for r in subset), st.median(r['pss_after_run_kib'] for r in subset))
        for val,key in zip(actual, ('median_ms','p95_ms','population_stddev_ms','median_session_creation_ms','median_pss_after_run_kib')):
            assert abs(val-control[key]) < 1e-6
        print(model,target,actual,[round(st.median(r['latency_ms']),3) for r in subset])
        out = root / 'figures' / (model+'-'+target+'.dat')
        out.parent.mkdir(exist_ok=True)
        out.write_text(''.join(f'{val:.6f} {idx/3:.6f}\n' for idx,val in enumerate(values,1)),encoding='ascii', newline='\n')
app = repo / 'build/qdc-device-results/main-app'
def load_samples(name):
    """Validate the complete sample list before indexing to avoid losing duplicate IDs."""
    records = json.loads((app / (name + '.json')).read_bytes())
    ids = [row['sample_id'] for row in records]
    if len(ids) != 10 or len(set(ids)) != 10:
        raise ValueError(f'{name}: expected exactly ten distinct samples')
    return dict(zip(ids, records))


cpu, npu, repeat = map(load_samples, ('cpu', 'npu', 'npu-repeat'))
assert len(cpu)==10 and cpu.keys()==npu.keys() and npu==repeat
for field in ('raw_text','final_text'):
    print(field,[k for k in cpu if cpu[k][field]!=npu[k][field]])
