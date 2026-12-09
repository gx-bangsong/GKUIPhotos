test ! -e ui-evidence.zip || { echo "ui-evidence.zip already exists"; exit 1; }
touch ui-evidence.zip
git fetch origin 1f97912d3884c66b9fd1fa882bc102f7bd413d37 && git cat-file blob 1f97912d3884c66b9fd1fa882bc102f7bd413d37 >> ui-evidence.zip
git fetch origin f55e20ad3456e00912008405f3bf2cae957a06cc && git cat-file blob f55e20ad3456e00912008405f3bf2cae957a06cc >> ui-evidence.zip
git fetch origin 69190fa331e00fb1f26150db7670de56e87b2890 && git cat-file blob 69190fa331e00fb1f26150db7670de56e87b2890 >> ui-evidence.zip
git fetch origin c5678e1bd4d3279f5fc9f5a0fa4624b42cd0104d && git cat-file blob c5678e1bd4d3279f5fc9f5a0fa4624b42cd0104d >> ui-evidence.zip
git fetch origin 8e1ef7bfce753cce4df3efc6f09dc4dcdfaf75ac && git cat-file blob 8e1ef7bfce753cce4df3efc6f09dc4dcdfaf75ac >> ui-evidence.zip
git fetch origin 532d5ee98fb0b16bb27ee5d2f1f0ab563f896f07 && git cat-file blob 532d5ee98fb0b16bb27ee5d2f1f0ab563f896f07 >> ui-evidence.zip
git fetch origin dcf2e943f9306103c6ca98d4b62051a560ef5412 && git cat-file blob dcf2e943f9306103c6ca98d4b62051a560ef5412 >> ui-evidence.zip
git fetch origin 680cd6c147b9b93e466a14e02bf677b2eeea1ea4 && git cat-file blob 680cd6c147b9b93e466a14e02bf677b2eeea1ea4 >> ui-evidence.zip
git fetch origin 15bf600fa6e031cbc7d1b49761d07ae26fd4b439 && git cat-file blob 15bf600fa6e031cbc7d1b49761d07ae26fd4b439 >> ui-evidence.zip
git fetch origin 602d9a904706ea954c6033dca5747d552038fc87 && git cat-file blob 602d9a904706ea954c6033dca5747d552038fc87 >> ui-evidence.zip
git fetch origin 28f09c05525d51a3d5f8df448daf0ef578df72d5 && git cat-file blob 28f09c05525d51a3d5f8df448daf0ef578df72d5 >> ui-evidence.zip
git fetch origin 879f1ea7dee965970e896eda13fa32801ae8ae96 && git cat-file blob 879f1ea7dee965970e896eda13fa32801ae8ae96 >> ui-evidence.zip
git fetch origin ed8f980ba336f84e9d6e3acae5985aa2117aaa22 && git cat-file blob ed8f980ba336f84e9d6e3acae5985aa2117aaa22 >> ui-evidence.zip
git fetch origin 749cb53b6147c4b441b87b9b801e6fbaacc2a33a && git cat-file blob 749cb53b6147c4b441b87b9b801e6fbaacc2a33a >> ui-evidence.zip
git fetch origin 73ce51975dbafd26a79d74107b2c856c84abeaa2 && git cat-file blob 73ce51975dbafd26a79d74107b2c856c84abeaa2 >> ui-evidence.zip
git fetch origin fbef1f441708ffb1b87742ff19b099d8d60dadf6 && git cat-file blob fbef1f441708ffb1b87742ff19b099d8d60dadf6 >> ui-evidence.zip
git fetch origin 919f49d9fd71013a361977adf0eef1af56ac197c && git cat-file blob 919f49d9fd71013a361977adf0eef1af56ac197c >> ui-evidence.zip
git fetch origin 3cccdfb1e8e374ea36adb46bbc028ad90eed5c04 && git cat-file blob 3cccdfb1e8e374ea36adb46bbc028ad90eed5c04 >> ui-evidence.zip
git fetch origin 84e364bbeacb5d10758bec6b3f073a3471395c01 && git cat-file blob 84e364bbeacb5d10758bec6b3f073a3471395c01 >> ui-evidence.zip
git fetch origin d058d295691d8a236ec68725368addd386025d11 && git cat-file blob d058d295691d8a236ec68725368addd386025d11 >> ui-evidence.zip
git fetch origin 5aeaa44d2263e121332d66564bb3928dc759506a && git cat-file blob 5aeaa44d2263e121332d66564bb3928dc759506a >> ui-evidence.zip
git fetch origin 59dc92fd3a8b4ea78b73c20b1b08b07c56de3807 && git cat-file blob 59dc92fd3a8b4ea78b73c20b1b08b07c56de3807 >> ui-evidence.zip
git fetch origin d415a8a2061615f64a45bc654aed1f4c7bc345c9 && git cat-file blob d415a8a2061615f64a45bc654aed1f4c7bc345c9 >> ui-evidence.zip
echo '943c4299e07ba203b1caf93d2753c0cfcc3ba77aeb897cb0df506d7594d48714  ui-evidence.zip' | sha256sum -c -
