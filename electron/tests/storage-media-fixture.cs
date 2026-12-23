using System;
using System.IO;
using System.Threading;

class StorageMediaFixture
{
    static int Main(string[] args)
    {
        string url = args[args.Length - 1];
        string id = url.Substring(url.LastIndexOf('=') + 1);
        if (Array.IndexOf(args, "--skip-download") >= 0)
        {
            if (id == "unavailable") return 1;
            Console.WriteLine("{\"id\":\"" + id + "\",\"title\":\"Sample " + id + "\",\"artist\":\"Artist\",\"album\":\"Album\",\"duration\":2,\"abr\":128}");
            return 0;
        }
        int output = Array.IndexOf(args, "-o");
        if (output < 0) return 1;
        if (id == "slowfixture") Thread.Sleep(20000);
        string sample = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "sample.wav");
        File.Copy(sample, args[output + 1], false);
        return 0;
    }
}
