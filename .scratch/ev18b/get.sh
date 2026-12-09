test ! -e ui-evidence.zip || { echo "ui-evidence.zip already exists"; exit 1; }
touch ui-evidence.zip
git fetch origin 066e3619779afa0e1bd16e158630f0f1ddb953cf && git cat-file blob 066e3619779afa0e1bd16e158630f0f1ddb953cf >> ui-evidence.zip
git fetch origin e65da075e1c79db72e35f5a4a40c6df1c4f58af2 && git cat-file blob e65da075e1c79db72e35f5a4a40c6df1c4f58af2 >> ui-evidence.zip
git fetch origin 84c55b4b4c19b2f1d30ec2994c0969fc4810e19e && git cat-file blob 84c55b4b4c19b2f1d30ec2994c0969fc4810e19e >> ui-evidence.zip
git fetch origin be29f24277b959f3f12bc765cffc95408ec2f38b && git cat-file blob be29f24277b959f3f12bc765cffc95408ec2f38b >> ui-evidence.zip
git fetch origin f971663853e93ce64e8e29a5f78f1e3461fa4585 && git cat-file blob f971663853e93ce64e8e29a5f78f1e3461fa4585 >> ui-evidence.zip
git fetch origin 3053f32ab7ddc8b8d827dea1ffd0cbebc31f86d6 && git cat-file blob 3053f32ab7ddc8b8d827dea1ffd0cbebc31f86d6 >> ui-evidence.zip
git fetch origin e07eceba7336609b62e46f5d24a92462591b60a2 && git cat-file blob e07eceba7336609b62e46f5d24a92462591b60a2 >> ui-evidence.zip
git fetch origin 48712f202b64ff326d2416d5cd41fbc311d19612 && git cat-file blob 48712f202b64ff326d2416d5cd41fbc311d19612 >> ui-evidence.zip
git fetch origin 4b1cd4f9534584b6e9b2a609fd42cb4b22ee8673 && git cat-file blob 4b1cd4f9534584b6e9b2a609fd42cb4b22ee8673 >> ui-evidence.zip
git fetch origin 18355df66edb26996e5e8487d8870a3021ae4b89 && git cat-file blob 18355df66edb26996e5e8487d8870a3021ae4b89 >> ui-evidence.zip
git fetch origin a02d4f04668f9d4a4e99a62098cb63c75992b8dc && git cat-file blob a02d4f04668f9d4a4e99a62098cb63c75992b8dc >> ui-evidence.zip
git fetch origin 876d8154c125293fe0e591fab91acb54ada58cb1 && git cat-file blob 876d8154c125293fe0e591fab91acb54ada58cb1 >> ui-evidence.zip
git fetch origin 7f89d67a8fee4e0ca41bbaec0a4975e9f26500b7 && git cat-file blob 7f89d67a8fee4e0ca41bbaec0a4975e9f26500b7 >> ui-evidence.zip
git fetch origin 4298568185cf2a709063a56d9416759f7873134d && git cat-file blob 4298568185cf2a709063a56d9416759f7873134d >> ui-evidence.zip
git fetch origin 811186199c3df69827e4c7bc86cff06490e94c9c && git cat-file blob 811186199c3df69827e4c7bc86cff06490e94c9c >> ui-evidence.zip
git fetch origin 7ba53542a00c177101a9ca4f5da4c7c4900af436 && git cat-file blob 7ba53542a00c177101a9ca4f5da4c7c4900af436 >> ui-evidence.zip
git fetch origin 45d7b0a555def88989c31f15299da4569d42f050 && git cat-file blob 45d7b0a555def88989c31f15299da4569d42f050 >> ui-evidence.zip
git fetch origin b8a1a132d95faabfc075c7e76c0823280266adec && git cat-file blob b8a1a132d95faabfc075c7e76c0823280266adec >> ui-evidence.zip
git fetch origin f57d7dc53b3ee2245d8c0c5f4246b7901747abce && git cat-file blob f57d7dc53b3ee2245d8c0c5f4246b7901747abce >> ui-evidence.zip
git fetch origin 2745637e94324b7dda39426cc9426ed0f4e31730 && git cat-file blob 2745637e94324b7dda39426cc9426ed0f4e31730 >> ui-evidence.zip
git fetch origin 70cc5cdab522b79e47c82c637e038813a2f9ec9f && git cat-file blob 70cc5cdab522b79e47c82c637e038813a2f9ec9f >> ui-evidence.zip
git fetch origin ce8f86143ab4acaf692292a36f630ae506eaa5aa && git cat-file blob ce8f86143ab4acaf692292a36f630ae506eaa5aa >> ui-evidence.zip
echo 'ea1b0e9e3b98e4398763bae837bad652d40b36c9d650625c4a00d62c295decc7  ui-evidence.zip' | sha256sum -c -
