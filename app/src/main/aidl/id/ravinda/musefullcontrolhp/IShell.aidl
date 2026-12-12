package id.ravinda.musefullcontrolhp;

interface IShell {
    String exec(String cmd, int timeoutSec) = 1;
}
