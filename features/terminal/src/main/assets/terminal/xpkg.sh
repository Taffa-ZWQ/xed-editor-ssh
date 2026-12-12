#!/bin/bash
# xpkg - package manager for the Xed terminal sandbox.
#
# Every tool is installed the way its upstream recommends: Rust through the official
# rustup installer, the rest through apt (or NodeSource for Node.js).

source "$LOCAL/bin/utils"

# rustup and cargo live outside the default PATH.
export PATH="$HOME/.cargo/bin:$PATH"
export DEBIAN_FRONTEND=noninteractive

PACKAGES="rust rust-android node python git build-tools"

rust_installed() { command_exists rustc && command_exists cargo; }
rust_android_installed() {
  rust_installed || return 1
  rustup target list --installed 2>/dev/null | grep -qx 'aarch64-linux-android'
}
node_installed() { command_exists node; }
python_installed() { command_exists python3; }
git_installed() { command_exists git; }
build_tools_installed() { command_exists gcc && command_exists make; }

is_installed() {
  case "$1" in
    rust) rust_installed ;;
    rust-android) rust_android_installed ;;
    node) node_installed ;;
    python) python_installed ;;
    git) git_installed ;;
    build-tools) build_tools_installed ;;
    *) return 2 ;;
  esac
}

apt_install() {
  info "Installing $*..."
  apt-get update -y && apt-get install -y "$@"
}

install_rust() {
  if rust_installed; then
    info "Rust is already installed: $(rustc --version)"
    return 0
  fi
  apt_install curl ca-certificates
  info "Installing Rust with rustup (official installer)..."
  curl --proto '=https' --tlsv1.2 -sSf https://sh.rustup.rs | sh -s -- -y --profile minimal || return 1
  # Make cargo/rustc available in future shells, including non-interactive ones.
  if ! grep -qs 'cargo/env' "$HOME/.bashrc"; then
    printf '\n. "$HOME/.cargo/env"\n' >> "$HOME/.bashrc"
  fi
  export PATH="$HOME/.cargo/bin:$PATH"
  success "Rust installed: $(rustc --version)"
}

install_node() {
  if node_installed; then
    info "Node.js is already installed: $(node --version)"
    return 0
  fi
  apt_install curl ca-certificates
  info "Installing Node.js LTS..."
  curl -fsSL https://deb.nodesource.com/setup_lts.x | bash - || return 1
  apt-get install -y nodejs || return 1
  success "Node.js installed: $(node --version), npm $(npm --version)"
}

install_python() {
  if python_installed; then
    info "Python is already installed: $(python3 --version)"
    return 0
  fi
  apt_install python3 python3-pip python3-venv || return 1
  success "Python installed: $(python3 --version)"
}

install_git() {
  if git_installed; then
    info "Git is already installed: $(git --version)"
    return 0
  fi
  apt_install git || return 1
  success "Git installed: $(git --version)"
}

install_build_tools() {
  if build_tools_installed; then
    info "C/C++ build tools are already installed"
    return 0
  fi
  apt_install build-essential || return 1
  success "C/C++ build tools installed"
}

install_rust_android() {
  install_rust || return 1
  info "Adding Android Rust targets (aarch64, armv7, x86_64)..."
  rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android || return 1
  success "Android Rust targets installed"
}

install_package() {
  case "$1" in
    rust) install_rust ;;
    rust-android) install_rust_android ;;
    node) install_node ;;
    python) install_python ;;
    git) install_git ;;
    build-tools) install_build_tools ;;
    *)
      # Anything else is treated as a regular apt package, so `xpkg install clang` works.
      apt_install "$1" || return 1
      ;;
  esac
}

usage() {
  cat <<EOF
xpkg - install developer tools inside the Xed terminal sandbox

Usage:
  xpkg list              Show packages and whether they are installed
  xpkg status            Print one "id=0|1" line per package (for scripts)
  xpkg install <id|package>...   Install a managed tool or any apt package
  xpkg remove <id|package>...    Remove a tool or apt package

Packages: $PACKAGES

Rust is installed with rustup, the official Rust installer. Names that are not listed
above are passed to apt, e.g. `xpkg install clang`.
EOF
}

case "$1" in
  list)
    printf '\n'
    for package in $PACKAGES; do
      if is_installed "$package"; then
        printf '  %-12s %s\n' "$package" "installed"
      else
        printf '  %-12s %s\n' "$package" "-"
      fi
    done
    printf '\n'
    ;;
  status)
    for package in $PACKAGES; do
      if is_installed "$package"; then
        echo "$package=1"
      else
        echo "$package=0"
      fi
    done
    ;;
  install)
    shift
    [ $# -eq 0 ] && { error "No package given"; usage; exit 2; }
    for package in "$@"; do
      install_package "$package" || exit 1
    done
    success "Done. Restart the terminal session if a new command is not found."
    ;;
  remove)
    shift
    [ $# -eq 0 ] && { error "No package given"; usage; exit 2; }
    for package in "$@"; do
      case "$package" in
        rust)
          info "Removing Rust..."
          rm -rf "$HOME/.cargo" "$HOME/.rustup"
          ;;
        rust-android)
          info "Removing Android Rust targets..."
          rustup target remove aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
          ;;
        node) apt-get remove -y nodejs ;;
        python) apt-get remove -y python3 python3-pip python3-venv ;;
        git) apt-get remove -y git ;;
        build-tools) apt-get remove -y build-essential ;;
        *) apt-get remove -y "$package" ;;
      esac
    done
    ;;
  "" | -h | --help | help) usage ;;
  *)
    error "Unknown command: $1"
    usage
    exit 2
    ;;
esac
