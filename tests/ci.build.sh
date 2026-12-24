#!/bin/bash
source ./set-env.sh

# Only the artifact of this build goes to Jahia: the suite deploys each file of ./artifacts.
mkdir -p ./artifacts
find ./artifacts -maxdepth 1 -name '*-SNAPSHOT.jar' -delete
if [[ -e ../target ]]; then
  cp ../target/*-SNAPSHOT.jar ./artifacts/
fi

version=$(node -p "require('./package.json').devDependencies['@jahia/cypress']")
echo Using @jahia/cypress@$version...
npx --yes --package "@jahia/cypress@$version" ci.build
