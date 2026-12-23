"""Makes the Maia-2 network the app downloads (see EngineNetwork.maia): CSSLab's rapid checkpoint, as the ONNX Runtime
runs it, its weights kept at half precision for half the size and widened again when loaded.

Needs Maia-2's source (github.com/CSSLab/maia2) and its weights (huggingface.co/shermansiu/maia2-rapid, model.safetensors),
with torch, onnx, safetensors, einops, pandas, pyzstd, chess and tqdm installed:

    python scripts/maia2-onnx.py <maia2 source folder> <model.safetensors> <out.onnx>
"""
import sys
import numpy as np
import onnx
import torch
from onnx import TensorProto, helper, numpy_helper
from safetensors.torch import load_file

source, weights, out = sys.argv[1:4]
sys.path.insert(0, source)
from maia2.main import MAIA2Model  # noqa: E402
from maia2.utils import create_elo_dict, get_all_possible_moves, parse_args  # noqa: E402

model = MAIA2Model(len(get_all_possible_moves()), create_elo_dict(), parse_args(source + '/maia2/configs/maia2-training-rapid.yaml'))
model.load_state_dict(load_file(weights), strict=True)
model.eval()


class Heads(torch.nn.Module):
    """The move scores and the value: the side-information head is for training only."""
    def __init__(self, m):
        super().__init__()
        self.m = m

    def forward(self, board, elo_self, elo_oppo):
        policy, _, value = self.m(board, elo_self, elo_oppo)
        return policy, value


full = out + '.full'
torch.onnx.export(Heads(model), (torch.zeros(1, 18, 8, 8), torch.zeros(1, dtype=torch.long), torch.zeros(1, dtype=torch.long)), full,
                  input_names=['board', 'elo_self', 'elo_oppo'], output_names=['policy', 'value'],
                  dynamic_axes={name: {0: 'n'} for name in ['board', 'elo_self', 'elo_oppo', 'policy', 'value']}, opset_version=17, dynamo=False)

m = onnx.load(full)
for init in list(m.graph.initializer):
    a = numpy_helper.to_array(init)
    if a.dtype != np.float32 or a.size < 1024:
        continue
    half = numpy_helper.from_array(a.astype(np.float16), init.name + '_half')
    m.graph.initializer.remove(init)
    m.graph.initializer.append(half)
    m.graph.node.insert(0, helper.make_node('Cast', [half.name], [init.name], to=TensorProto.FLOAT))
onnx.checker.check_model(m)
onnx.save(m, out)
